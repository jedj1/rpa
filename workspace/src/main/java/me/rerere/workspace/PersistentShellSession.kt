package me.rerere.workspace

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * 每个工作区一个常驻 proot+shell 会话: 省掉每条命令 0.5-1.5s 的 proot 启动开销.
 *
 * 协议: 往 shell 的 stdin 写一行包装命令
 *   cd -- '<cwd>' && eval '<cmd>'; printf '\n<sentinel>:%d:\n' $?
 * 然后从 stdout 逐行读到 sentinel 行为止, exit code 从 sentinel 解析. stderr 由独立线程有界收集.
 *
 * 任何异常(进程死亡/读超时/sentinel 缺失/输出爆量)都会抛 IOException, 由
 * [PersistentShellSessionPool] 丢弃会话并回落到调用方的一次性 runner.
 * 纯 JVM(无 Android/kotlinx 依赖), 便于 JVM 单测.
 */
class PersistentShellSessionPool(
    private val processFactory: (WorkspaceShellContext) -> Process?,
    private val maxIdleMillis: Long = DEFAULT_MAX_IDLE_MILLIS,
) {
    private val lock = Any()
    private val sessions = HashMap<String, PersistentShellSession>()

    /**
     * 执行一条命令. 会话不可用/出错时返回 null, 由调用方回落到一次性执行.
     * 整个执行在池锁下串行: 并发的 workspace 工具(如 Track A 并行批次)在这里排队,
     * 保证同一个 shell 的 stdin/stdout 不会交错.
     */
    fun execute(context: WorkspaceShellContext): WorkspaceCommandResult? {
        if (!WorkspaceManager.isUsableRootfs(context.linuxDir)) return null
        synchronized(lock) {
            val session = sessions[context.root]
                ?.takeIf { it.isAlive && !it.isIdleExpired(maxIdleMillis) }
                ?: PersistentShellSession.spawn(processFactory, context)?.also {
                    sessions[context.root] = it
                }
                ?: return null
            session.touch()
            return try {
                session.execute(context)
            } catch (t: Throwable) {
                // 会话已不可信: 丢弃, 下次命令重建; 调用方回落一次性执行
                evict(context.root)
                null
            }
        }
    }

    /** 丢弃某工作区的常驻会话(重装/删除工作区时调用, 避免 shell 持有被删目录的 fd). */
    fun evict(root: String) {
        synchronized(lock) { sessions.remove(root)?.close() }
    }

    fun closeAll() {
        synchronized(lock) {
            sessions.values.forEach { it.close() }
            sessions.clear()
        }
    }

    companion object {
        const val DEFAULT_MAX_IDLE_MILLIS = 5L * 60 * 1000
    }
}

class PersistentShellSession private constructor(
    private val process: Process,
    private val sentinelPrefix: String,
) {
    private val stdoutQueue = LinkedBlockingQueue<String>()
    private val stderrBuffer = StringBuilder()
    private val stdout = StringBuilder()

    @Volatile
    private var exited = false

    @Volatile
    private var lastUsedAt = System.nanoTime()

    val isAlive: Boolean get() = process.isAlive && !exited

    fun touch() {
        lastUsedAt = System.nanoTime()
    }

    fun isIdleExpired(maxIdleMillis: Long): Boolean =
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastUsedAt) > maxIdleMillis

    init {
        // stdout 逐行转发到队列; EOF(进程退出/管道断)时唤醒 poll 方
        Thread {
            try {
                BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).useLines { lines ->
                    lines.forEach { stdoutQueue.put(it) }
                }
            } catch (_: Exception) {
            }
            exited = true
            stdoutQueue.put(EOF_WAKE)
        }.apply {
            isDaemon = true
            name = "rikka-persistent-shell-stdout"
        }.start()
        // stderr 有界收集, 不阻塞
        Thread {
            try {
                BufferedReader(InputStreamReader(process.errorStream, Charsets.UTF_8)).useLines { lines ->
                    lines.forEach { line ->
                        synchronized(stderrBuffer) {
                            if (stderrBuffer.length < MAX_OUTPUT_CHARS) stderrBuffer.append(line).append('\n')
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }.apply {
            isDaemon = true
            name = "rikka-persistent-shell-stderr"
        }.start()
    }

    fun execute(context: WorkspaceShellContext): WorkspaceCommandResult {
        touch()
        stdout.setLength(0)
        synchronized(stderrBuffer) { stderrBuffer.setLength(0) }
        stdoutQueue.clear()
        if (!isAlive) throw IOException("persistent shell is not alive")

        val cwd = WorkspaceManager.ROOTFS_WORKSPACE_DIR +
            (context.cwd.trim().trim('/').takeIf { it.isNotEmpty() }?.let { "/$it" } ?: "")
        process.outputStream.write((wrapCommand(context.command, cwd, sentinelPrefix) + "\n").toByteArray(Charsets.UTF_8))
        process.outputStream.flush()

        val deadline = System.nanoTime() + context.timeoutMillis * 1_000_000
        while (true) {
            val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (remainingMs <= 0) throw IOException("persistent shell read timed out after ${context.timeoutMillis}ms")
            val line = stdoutQueue.poll(remainingMs, TimeUnit.MILLISECONDS)
                ?: throw IOException("persistent shell read timed out after ${context.timeoutMillis}ms")
            if (line == EOF_WAKE || exited) throw IOException("persistent shell exited before sentinel")
            val exit = parseExit(line, sentinelPrefix)
            if (exit != null) {
                return WorkspaceCommandResult(
                    exitCode = exit,
                    stdout = capOutput(stdout.toString()),
                    stderr = capOutput(synchronized(stderrBuffer) { stderrBuffer.toString() }),
                )
            }
            stdout.append(line).append('\n')
            if (stdout.length > MAX_OUTPUT_CHARS) {
                throw IOException("persistent shell output exceeded $MAX_OUTPUT_CHARS chars without sentinel")
            }
        }
    }

    fun close() {
        runCatching { process.outputStream.close() }
        runCatching { process.destroy() }
    }

    companion object {
        private const val EOF_WAKE = "\u0000rikka-eof-wake\u0000"

        /** 纯函数: 会话内一条命令的 stdin 包装(cd → eval → sentinel 打印 exit code). */
        fun wrapCommand(command: String, cwd: String, sentinelPrefix: String): String =
            "cd -- ${shellQuote(cwd)} && eval ${shellQuote(command)}; printf '\\n%s:%d:\\n' ${shellQuote(sentinelPrefix)} \$?"

        fun shellQuote(s: String): String = "'" + s.replace("'", "'\"'\"'") + "'"

        /** 纯函数: sentinel 行 `PREFIX:<exit>:` 解析 exit code; 非 sentinel 行返回 null. */
        fun parseExit(line: String, sentinelPrefix: String): Int? {
            if (!line.startsWith(sentinelPrefix)) return null
            return line.removePrefix(sentinelPrefix)
                .removePrefix(":")
                .substringBefore(':')
                .trim()
                .toIntOrNull()
        }

        private fun capOutput(text: String): String =
            if (text.length > MAX_OUTPUT_CHARS) text.take(MAX_OUTPUT_CHARS) else text

        fun spawn(
            processFactory: (WorkspaceShellContext) -> Process?,
            context: WorkspaceShellContext,
        ): PersistentShellSession? = try {
            processFactory(context)?.let { process ->
                PersistentShellSession(
                    process = process,
                    sentinelPrefix = "__RIKKA_DONE_" + UUID.randomUUID().toString().replace("-", "") + "__",
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
