package me.rerere.rikkahub.di

import android.content.Context
import android.os.Environment
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.files.SkillManager
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.FavoriteRepository
import me.rerere.rikkahub.data.repository.FolderRepository
import me.rerere.rikkahub.data.repository.FilesRepository
import me.rerere.rikkahub.data.repository.GenMediaRepository
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.workspace.PersistentShellSessionPool
import me.rerere.workspace.ProotShellRunner
import me.rerere.workspace.RootfsInstaller
import me.rerere.workspace.WorkspaceBindMount
import me.rerere.workspace.WorkspaceManager
import org.koin.dsl.module
import java.io.File

val repositoryModule = module {
    single {
        ConversationRepository(get(), get(), get(), get(), get(), get(), get())
    }

    single {
        FolderRepository(get(), get())
    }

    single {
        MemoryRepository(get())
    }

    single {
        GenMediaRepository(get())
    }

    single {
        FilesRepository(get())
    }

    single {
        FavoriteRepository(get())
    }

    single {
        val context: Context = get()
        val prootRunner = ProotShellRunner(
            nativeLibraryDir = File(context.applicationInfo.nativeLibraryDir),
        )
        WorkspaceManager(
            baseDir = File(context.filesDir, "workspaces"),
            shellRunner = prootRunner,
            persistentShellPool = PersistentShellSessionPool(
                processFactory = { ctx -> prootRunner.startPersistent(ctx) },
            ),
            // 同一份挂载表既用于 PRoot 的 -b 参数, 也用于文件工具的路径解析, 避免两处漂移
            bindMounts = buildList {
                add(WorkspaceBindMount(
                    source = File(context.filesDir, FileFolders.SKILLS).apply { mkdirs() },
                    target = "/skills",
                ))
                add(WorkspaceBindMount(
                    source = File(context.filesDir, FileFolders.TOOL_OUTPUTS).apply { mkdirs() },
                    target = "/tool_outputs",
                ))
                add(WorkspaceBindMount(
                    source = File(context.filesDir, FileFolders.UPLOAD).apply { mkdirs() },
                    target = "/upload",
                ))
                // 应用专属外部目录: 无需任何权限, 文件管理器里可见
                context.getExternalFilesDir(null)?.let { shared ->
                    add(WorkspaceBindMount(source = shared, target = "/shared"))
                }
                // 公共目录需要「所有文件访问权限」授权, 未授权时 shell 内读写会报权限错误
                add(WorkspaceBindMount(
                    source = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    target = "/storage/Download",
                ))
                add(WorkspaceBindMount(
                    source = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                    target = "/storage/Documents",
                ))
            },
        )
    }

    single {
        RootfsInstaller(get())
    }

    single {
        WorkspaceRepository(get(), get(), get(), get())
    }

    single {
        FilesManager(get(), get(), get())
    }

    single {
        SkillManager(get(), get())
    }
}
