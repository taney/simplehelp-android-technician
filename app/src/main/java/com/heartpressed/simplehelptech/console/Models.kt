package com.heartpressed.simplehelptech.console

import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.RemoteMachine

data class TechUser(
    val uniqueID: String,
    val displayName: String,
    val username: String,
    val emailAddress: String,
    val canRemoteAccess: Boolean,
    val canRemoteSupport: Boolean,
    val allowRemoteWork: Boolean,
    val allowRemoteWorkMachinePicking: Boolean,
) {
    val canViewMachineList: Boolean
        get() = canRemoteAccess || (allowRemoteWork && allowRemoteWorkMachinePicking)

    val basicTechUser: Map<String, Any?>
        get() = linkedMapOf(
            "uniqueID" to uniqueID,
            "displayName" to displayName,
            "username" to username,
            "emailAddress" to emailAddress,
            "isOnline" to true,
        )

    companion object {
        fun parse(value: JsonValue): TechUser {
            val permissions = value["permissions"]
            return TechUser(
                uniqueID = value["uniqueID"].string ?: value["uniqueID"].int?.toString() ?: "",
                displayName = value["displayName"].string ?: "",
                username = value["username"].string ?: "",
                emailAddress = value["emailAddress"].string ?: "",
                canRemoteAccess = permissions["canRemoteAccess"].bool ?: true,
                canRemoteSupport = permissions["canRemoteSupport"].bool ?: false,
                allowRemoteWork = value["allowRemoteWork"].bool ?: false,
                allowRemoteWorkMachinePicking = value["allowRemoteWorkMachinePicking"].bool ?: false,
            )
        }
    }
}

data class SupportCustomer(
    val customerID: String,
    val os: String,
    val username: String,
    val summary: String,
) {
    companion object {
        fun parse(value: JsonValue): SupportCustomer? {
            val id = value["customerID"].string ?: return null
            val details = value["details"]
            val summary = details.obj?.entries?.joinToString(" · ") { "${it.key}: ${JsonValue(it.value).string ?: ""}" }
                ?: value["username"].string
                ?: id
            return SupportCustomer(
                customerID = id,
                os = value["os"].string ?: "",
                username = value["username"].string ?: "",
                summary = summary,
            )
        }
    }
}

data class SupportSessionInfo(
    val sessionID: String,
    val customer: SupportCustomer?,
) {
    companion object {
        fun parse(value: JsonValue): SupportSessionInfo? {
            val id = value["sessionID"].string ?: return null
            return SupportSessionInfo(
                sessionID = id,
                customer = SupportCustomer.parse(value["customer"]),
            )
        }
    }
}

data class ConsoleUiState(
    val user: TechUser? = null,
    val machines: List<RemoteMachine> = emptyList(),
    val customers: List<SupportCustomer> = emptyList(),
    val sessions: List<SupportSessionInfo> = emptyList(),
    val connectionDetail: String = "Disconnected",
    val isReady: Boolean = false,
    val isReconnecting: Boolean = false,
    val isRefreshingMachines: Boolean = false,
    val lastError: String? = null,
    val query: String = "",
    val onlineOnly: Boolean = false,
    val selectedTab: Int = 0,
)
