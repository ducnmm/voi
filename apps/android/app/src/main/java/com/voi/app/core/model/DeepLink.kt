package com.voi.app.core.model

import java.net.URI

/**
 * Parses Voi deep links across custom scheme (`voi://`) and HTTPS universal/app links:
 * - `voi://create` / `https://<host>/create`
 * - `voi://join/session/{token}` / `https://<host>/join/session/{token}`
 * - `voi://join/group/{token}` / `https://<host>/join/group/{token}`
 * - `voi://invites/{token}` / `https://<host>/invites/{token}`
 */
sealed interface VoiDeepLink {
    data object CreateSession : VoiDeepLink
    data class JoinSession(val token: String) : VoiDeepLink
    data class JoinGroup(val token: String) : VoiDeepLink

    val tokenOrNull: String?
        get() = when (this) {
            is JoinSession -> token
            is JoinGroup -> token
            CreateSession -> null
        }

    companion object {
        fun parse(raw: String?): VoiDeepLink? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase() ?: return null

            val segments = buildList {
                if (scheme == "voi" && !uri.host.isNullOrBlank()) {
                    add(uri.host.lowercase())
                }
                uri.path.orEmpty()
                    .split("/")
                    .filter { it.isNotBlank() }
                    .forEach { add(it) }
            }

            if (segments.isEmpty()) return null
            if (segments.size == 1 && segments[0].equals("create", ignoreCase = true)) {
                return CreateSession
            }
            if (segments.size >= 2 && segments[0].equals("invites", ignoreCase = true)) {
                val token = segments[1].trim()
                if (token.isNotEmpty()) return JoinSession(token)
            }
            if (segments.size >= 3 && segments[0].equals("join", ignoreCase = true)) {
                val kind = segments[1].lowercase()
                val token = segments[2].trim()
                if (token.isEmpty()) return null
                return when (kind) {
                    "session" -> JoinSession(token)
                    "group" -> JoinGroup(token)
                    else -> null
                }
            }
            return null
        }

        /** Extracts an invite token whether the user pasted a full URL or a bare token. */
        fun extractInviteToken(input: String): String {
            val trimmed = input.trim()
            parse(trimmed)?.tokenOrNull?.let { return it }
            return trimmed
        }
    }
}
