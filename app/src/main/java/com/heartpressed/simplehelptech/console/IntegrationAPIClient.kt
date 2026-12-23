package com.heartpressed.simplehelptech.console

import com.heartpressed.simplehelptech.auth.AuthClient
import com.heartpressed.simplehelptech.protocol.DiskVolume
import com.heartpressed.simplehelptech.protocol.JsonCodec
import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.MachineDiskInfo
import com.heartpressed.simplehelptech.protocol.MachineNetworkInfo
import com.heartpressed.simplehelptech.protocol.MachineProperty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class IntegrationAPIClient(
    private val auth: AuthClient,
    private val tokenProvider: () -> String,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val hasToken: Boolean
        get() = tokenProvider().trim().isNotEmpty()

    suspend fun fetchLANIPs(machineID: String): List<String> = withContext(Dispatchers.IO) {
        if (!hasToken) return@withContext emptyList()
        val details = post("/api/v1/machines/get", mapOf("machineID" to machineID))
        var ips = details?.let { MachineNetworkInfo.lanIPs(unwrapMachine(it, machineID)) }.orEmpty()
        if (ips.isEmpty()) {
            ips = MachineNetworkInfo.lanIPs(fetchProperties(machineID))
        }
        ips
    }

    suspend fun fetchDisks(machineID: String): List<DiskVolume> = withContext(Dispatchers.IO) {
        if (!hasToken) return@withContext emptyList()
        var volumes = emptyList<DiskVolume>()
        post("/api/v1/machines/get", mapOf("machineID" to machineID))?.let {
            volumes = MachineDiskInfo.merging(volumes, MachineDiskInfo.volumes(unwrapMachine(it, machineID)))
        }
        post("/api/v1/machines/monitoring/get", mapOf("machineID" to machineID))?.let {
            volumes = MachineDiskInfo.merging(volumes, MachineDiskInfo.volumes(unwrapMachine(it, machineID)))
        }
        if (volumes.isEmpty()) {
            volumes = MachineDiskInfo.volumes(fetchProperties(machineID))
        }
        volumes
    }

    private fun fetchProperties(machineID: String): List<MachineProperty> {
        val json = post(
            "/api/v1/machines/properties/get",
            mapOf("machineID" to machineID, "includeInherited" to true),
        ) ?: return emptyList()
        val array = json["properties"].array ?: json.array ?: return emptyList()
        return array.mapNotNull { item ->
            val key = item["key"].string ?: item["name"].string ?: return@mapNotNull null
            if (key.isBlank()) null else MachineProperty(key, item["value"].string.orEmpty())
        }
    }

    private fun unwrapMachine(json: JsonValue, machineID: String): JsonValue {
        json.array?.let { array ->
            return array.firstOrNull { it["machineID"].string == machineID } ?: array.firstOrNull() ?: json
        }
        if (json["machine"].obj != null) return json["machine"]
        return json
    }

    private fun post(path: String, body: Map<String, Any?>): JsonValue? {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return null
        val request = Request.Builder()
            .url(auth.serverURL.trimEnd('/') + path)
            .header("Authorization", "Bearer $token")
            .post(JsonCodec.stringify(body).toRequestBody(jsonMedia))
            .build()
        return try {
            auth.http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) JsonValue.parse("{}") else JsonValue.parse(text)
            }
        } catch (_: Exception) {
            null
        }
    }
}
