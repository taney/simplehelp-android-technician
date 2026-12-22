package com.heartpressed.simplehelptech.toolbox

import com.heartpressed.simplehelptech.auth.AuthClient
import com.heartpressed.simplehelptech.protocol.JsonCodec
import com.heartpressed.simplehelptech.protocol.JsonValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class ToolboxItem(
    val toolID: String,
    val name: String,
    val type: String = "script",
    val notes: String = "",
    val targetOperatingSystem: String = "",
) {
    val id: String get() = toolID.ifBlank { name }

    companion object {
        fun parse(value: JsonValue): ToolboxItem? {
            val name = value["name"].string ?: return null
            return ToolboxItem(
                toolID = value["toolID"].string ?: value["id"].string ?: name,
                name = name,
                type = value["type"].string ?: "script",
                notes = value["notes"].string ?: "",
                targetOperatingSystem = value["targetOperatingSystem"].string ?: "",
            )
        }
    }
}

data class ToolboxRunStatus(
    val runID: String,
    val complete: Boolean,
    val detail: String,
    val output: String = "",
)

class ToolboxClient(
    private val auth: AuthClient,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun listTools(username: String): List<ToolboxItem> = withContext(Dispatchers.IO) {
        val body = mapOf("username" to username)
        val json = postFirst(
            paths = listOf("/api/v1/tools/list", "/tools/list"),
            body = body,
        )
        val array = json.array
            ?: json["tools"].array
            ?: json["items"].array
            ?: emptyList()
        array.mapNotNull(ToolboxItem::parse)
    }

    suspend fun runTool(username: String, tool: ToolboxItem, machineID: String): ToolboxRunStatus = withContext(Dispatchers.IO) {
        val json = postFirst(
            paths = listOf("/api/v1/tools/run", "/tools/run"),
            body = mapOf(
                "username" to username,
                "toolID" to tool.toolID,
                "toolName" to tool.name,
                "machineID" to machineID,
                "machineIDs" to listOf(machineID),
            ),
        )
        val runID = json["runID"].string ?: json.string.orEmpty()
        if (runID.isBlank()) {
            ToolboxRunStatus(runID = "", complete = true, detail = json["reason"].string ?: "Tool run requested")
        } else {
            poll(runID)
        }
    }

    private suspend fun poll(runID: String): ToolboxRunStatus {
        repeat(20) {
            val status = postFirst(
                paths = listOf("/api/v1/tools/run/status", "/tools/run/status"),
                body = mapOf("runID" to runID),
            )
            val complete = status["complete"].bool ?: false
            val outputJson = runCatching {
                postFirst(
                    paths = listOf("/api/v1/tools/run/output", "/tools/run/output"),
                    body = mapOf("runID" to runID),
                )
            }.getOrNull()
            val output = outputJson?.get("machines")?.array?.joinToString("\n") { machine ->
                listOfNotNull(
                    machine["stdout"].string,
                    machine["stderr"].string,
                    machine["preLaunchError"].string,
                ).filter { it.isNotBlank() }.joinToString("\n")
            }.orEmpty()
            if (complete) {
                return ToolboxRunStatus(runID, true, "Complete", output)
            }
            kotlinx.coroutines.delay(1500)
        }
        return ToolboxRunStatus(runID, false, "Still running", "")
    }

    private fun postFirst(paths: List<String>, body: Map<String, Any?>): JsonValue {
        var lastError: Exception? = null
        for (path in paths) {
            try {
                return post(path, body)
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("Toolbox request failed")
    }

    private fun post(path: String, body: Map<String, Any?>): JsonValue {
        auth.restorePersistedCookies()
        val request = Request.Builder()
            .url(auth.serverURL + path)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(JsonCodec.stringify(body).toRequestBody(jsonMedia))
            .build()
        auth.http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Toolbox HTTP ${response.code} for $path")
            }
            if (text.isBlank()) return JsonValue.parse("{}")
            val parsed = JsonCodec.parseOrNull(text) ?: JsonValue.parse("{}")
            if (parsed["success"].bool == false) {
                throw IllegalStateException(parsed["reason"].string ?: "Toolbox request failed")
            }
            return parsed
        }
    }
}
