package me.rerere.rikkahub.data.ai.tools

import java.io.File
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Pre-execution validator for tool arguments.
 *
 * Catches obviously-bad calls (missing required args, absolute paths that cannot exist)
 * before the tool runs, returning the same structured error-envelope shape the tools
 * themselves produce — so the model gets faster, cheaper feedback without a wasted execution.
 *
 * Design rule: ZERO false positives. Only checks that mirror what the tool itself would
 * reject are performed. Anything ambiguous (`~/...` tilde paths, `file://` / `content://`
 * URIs, saved SSH hosts) is skipped and left to the tool.
 */
object ToolArgValidator {

    /**
     * Validate arguments for a specific tool. Returns a structured error JSON string if
     * validation fails, or null if the arguments look valid (or cannot be checked statically).
     */
    fun validate(toolName: String, args: JsonElement): String? {
        val obj = args as? JsonObject ?: return null

        return when (toolName) {
            // Existence is meaningful for the read/stat/delete family. write_text_file is
            // excluded: the tool auto-creates missing parent directories, and a pre-flight
            // existence check would contradict that documented behaviour.
            "read_file", "delete_file", "file_info" -> validatePathArg(obj, checkExists = true)
            "write_text_file" -> validatePathArg(obj, checkExists = false)
            "list_files" -> validateDirArg(obj, argName = "path")
            "find_files" -> validateDirArg(obj, argName = "root")
            "ssh_exec" -> validateSshExec(obj)
            "termux_run_command" -> validateTermuxCommand(obj)
            else -> null // No static validation for this tool
        }
    }

    /**
     * read_file / delete_file / file_info / write_text_file all require a non-blank `path`.
     * Existence is checked ONLY for absolute local paths — `~/...` (expanded by the tool),
     * `file://` and `content://` URIs are skipped.
     */
    private fun validatePathArg(obj: JsonObject, checkExists: Boolean): String? {
        val path = obj["path"]?.jsonPrimitive?.contentOrNull
        if (path.isNullOrBlank()) {
            return buildError("missing_required_arg", "The 'path' argument is required and must be a non-empty string.")
        }
        if (checkExists && path.startsWith("/")) {
            if (!File(path).exists()) {
                return buildError("file_not_found", "The path '$path' does not exist on the device.")
            }
        }
        return null
    }

    /** list_files (`path`) / find_files (`root`) require an existing local directory. */
    private fun validateDirArg(obj: JsonObject, argName: String): String? {
        val pathStr = obj[argName]?.jsonPrimitive?.contentOrNull
        if (pathStr.isNullOrBlank()) {
            return buildError("missing_required_arg", "The '$argName' argument is required.")
        }
        if (pathStr.startsWith("/") && !File(pathStr).exists()) {
            return buildError("directory_not_found", "The directory '$pathStr' does not exist.")
        }
        return null
    }

    /**
     * ssh_exec requires host + user + command (its schema's required list).
     * ssh_upload / ssh_download are deliberately NOT validated here: they address hosts by
     * saved `name`, not host/user, so a host/user check would false-reject valid calls.
     */
    private fun validateSshExec(obj: JsonObject): String? {
        val host = obj["host"]?.jsonPrimitive?.contentOrNull
        val user = obj["user"]?.jsonPrimitive?.contentOrNull
        val command = obj["command"]?.jsonPrimitive?.contentOrNull
        if (host.isNullOrBlank()) return buildError("missing_required_arg", "'host' is required for ssh_exec.")
        if (user.isNullOrBlank()) return buildError("missing_required_arg", "'user' is required for ssh_exec.")
        if (command.isNullOrBlank()) return buildError("missing_required_arg", "'command' is required for ssh_exec.")
        return null
    }

    private fun validateTermuxCommand(obj: JsonObject): String? {
        val command = obj["command"]?.jsonPrimitive?.contentOrNull
        val executable = obj["executable"]?.jsonPrimitive?.contentOrNull
        if (command.isNullOrBlank() && executable.isNullOrBlank()) {
            return buildError("missing_required_arg", "Either 'command' or 'executable' must be provided for termux_run_command.")
        }
        return null
    }

    /** JsonObject.toString() serializes to valid JSON (JsonElement contract) — no encoder needed. */
    private fun buildError(code: String, detail: String): String {
        return buildJsonObject {
            put("error", JsonPrimitive(code))
            put("detail", JsonPrimitive(detail))
            put("recovery", JsonPrimitive("Fix the arguments and retry. Do not retry with identical invalid arguments."))
        }.toString()
    }
}
