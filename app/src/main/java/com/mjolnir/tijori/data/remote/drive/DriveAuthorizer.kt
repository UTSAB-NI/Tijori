package com.mjolnir.tijori.data.remote.drive

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.mjolnir.tijori.data.remote.auth.AuthManager
import com.mjolnir.tijori.util.await
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DriveAuth {
    data class Token(val accessToken: String) : DriveAuth
    /** First time only: Google must show its consent screen. Launch this IntentSender. */
    data class NeedsConsent(val intentSender: IntentSender) : DriveAuth
    data class Failure(val message: String) : DriveAuth
}

/**
 * AUTHORIZATION: "may this app touch the user's Drive app-data folder?"
 * (Step 8's sign-in only said who the user is.) Returns a short-lived access token;
 * there is no refresh token to store, because we ask again each time and Google Play
 * services answers silently once consent has been given.
 */
@Singleton
class DriveAuthorizer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authManager: AuthManager,
) {
    private val client get() = Identity.getAuthorizationClient(context)

    suspend fun authorize(): DriveAuth {
        val email = authManager.account.value?.email
            ?: return DriveAuth.Failure("Sign in with Google first")
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SCOPE_APPDATA)))
                .setAccount(Account(email, "com.google"))
                .build()
            val result = client.authorize(request).await()
            val pending = result.pendingIntent
            when {
                result.hasResolution() && pending != null -> DriveAuth.NeedsConsent(pending.intentSender)
                result.accessToken != null -> DriveAuth.Token(result.accessToken!!)
                else -> DriveAuth.Failure("Google did not return an access token")
            }
        } catch (e: Exception) {
            DriveAuth.Failure(e.message ?: "Authorization failed")
        }
    }

    /** Reads the result after the consent screen closes. */
    fun tokenFromConsentResult(data: Intent?): String? = try {
        client.getAuthorizationResultFromIntent(data).accessToken
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val SCOPE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    }
}
