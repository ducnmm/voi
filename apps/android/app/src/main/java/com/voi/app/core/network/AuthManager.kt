package com.voi.app.core.network

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.voi.app.BuildConfig
import com.voi.app.core.model.UserDto
import com.voi.app.core.storage.PreferencesStore
import com.voi.app.core.storage.TokenStore

sealed interface GoogleSignInOutcome {
    data class Success(val user: UserDto) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

class AuthManager(
    private val api: VoiApiClient,
    private val tokenStore: TokenStore,
    private val preferences: PreferencesStore
) {
    val isSignedIn: Boolean get() = !tokenStore.accessToken.isNullOrBlank()

    /**
     * Restores persisted Keystore session: calls `GET /me`, falling back to
     * refresh rotation when the 15-minute access token has expired.
     */
    suspend fun restoreSession(): UserDto? {
        if (tokenStore.accessToken.isNullOrBlank() && tokenStore.refreshToken.isNullOrBlank()) {
            return null
        }
        if (tokenStore.accessToken.isNullOrBlank() && !tokenStore.refreshToken.isNullOrBlank()) {
            api.refreshAccessToken() ?: return null
        }
        return runCatching { api.me() }.getOrNull() ?: run {
            val rotated = api.refreshAccessToken(failedAccessToken = tokenStore.accessToken)
            if (rotated != null) runCatching { api.me() }.getOrNull() else null
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInOutcome {
        val serverClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (serverClientId.isEmpty()) {
            return GoogleSignInOutcome.Error("Google Sign-In client ID is not configured.")
        }
        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = activityContext
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val authRes = api.googleLogin(googleCred.idToken)
                registerPendingPushToken()
                GoogleSignInOutcome.Success(authRes.user)
            } else {
                GoogleSignInOutcome.Error("Unexpected Google credential type.")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (err: Exception) {
            GoogleSignInOutcome.Error(err.message ?: "Google Sign-In failed.")
        }
    }

    suspend fun signInDev(email: String, displayName: String? = null): UserDto {
        val res = api.devLogin(email, displayName)
        registerPendingPushToken()
        return res.user
    }

    suspend fun registerPendingPushToken(explicitToken: String? = null) {
        val token = explicitToken ?: preferences.current().pushDeviceToken ?: return
        if (token.length < 16 || tokenStore.accessToken.isNullOrBlank()) return
        if (explicitToken != null) {
            preferences.setPushDeviceToken(explicitToken)
        }
        runCatching {
            api.registerPushDevice(deviceToken = token, appVersion = BuildConfig.VERSION_NAME)
        }
    }

    suspend fun signOut() {
        val pushToken = preferences.current().pushDeviceToken
        if (!pushToken.isNullOrBlank() && !tokenStore.accessToken.isNullOrBlank()) {
            runCatching { api.unregisterPushDevice(pushToken) }
        }
        val refresh = tokenStore.refreshToken
        if (!refresh.isNullOrBlank()) {
            runCatching { api.logout(refresh) }
        }
        tokenStore.clear()
    }

    suspend fun deleteAccount() {
        api.deleteAccount()
        tokenStore.clear()
    }
}
