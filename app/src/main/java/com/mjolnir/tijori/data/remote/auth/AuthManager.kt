package com.mjolnir.tijori.data.remote.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.mjolnir.tijori.BuildConfig
import com.mjolnir.tijori.domain.model.UserAccount
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SignInResult {
    data class Success(val account: UserAccount) : SignInResult
    data object Cancelled : SignInResult
    data class Failure(val message: String) : SignInResult
}

/**
 * "Who is the user?" Google Sign-In through Credential Manager.
 *
 * This is AUTHENTICATION (identity). Permission to touch Google Drive is a separate
 * AUTHORIZATION step added in Step 9.
 */
@Singleton
class AuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences("tijori_account", Context.MODE_PRIVATE)

    private val _account = MutableStateFlow(loadAccount())
    val account: StateFlow<UserAccount?> = _account.asStateFlow()

    val isConfigured: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    /** Whether the one-time "sign in?" screen has already been shown. */
    var introSeen: Boolean
        get() = prefs.getBoolean(KEY_INTRO, false)
        set(value) = prefs.edit().putBoolean(KEY_INTRO, value).apply()

    /** [activityContext] must be an Activity: Credential Manager shows its bottom sheet from it. */
    suspend fun signIn(activityContext: Context): SignInResult {
        if (!isConfigured) return SignInResult.Failure("Google Sign-In is not configured")

        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setNonce(newNonce()) // binds the token to this request (replay protection)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()

        return try {
            val credential = CredentialManager.create(activityContext)
                .getCredential(activityContext, request)
                .credential

            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                val account = UserAccount(email = google.email ?: google.uniqueId, displayName = google.displayName)
                saveAccount(account)
                SignInResult.Success(account)
            } else {
                SignInResult.Failure("Unexpected credential type")
            }
        } catch (e: GetCredentialCancellationException) {
            // Also what Credential Manager reports when the sheet is dismissed by a bad OAuth setup.
            Log.w(TAG, "sign-in cancelled: ${e.type}")
            SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "sign-in no credential: ${e.type}")
            SignInResult.Failure("No Google account found on this device. Add one in Settings.")
        } catch (e: GetCredentialException) {
            Log.w(TAG, "sign-in failed: ${e.type}")
            SignInResult.Failure("Sign-in failed (${e.type.substringAfterLast('.')}): ${e.message ?: "no details"}")
        } catch (e: GoogleIdTokenParsingException) {
            Log.w(TAG, "sign-in token parsing failed")
            SignInResult.Failure("Could not read Google's response")
        }
    }

    suspend fun signOut(activityContext: Context) {
        // Tells Credential Manager to forget the signed-in state for this app.
        runCatching { CredentialManager.create(activityContext).clearCredentialState(ClearCredentialStateRequest()) }
        prefs.edit().remove(KEY_EMAIL).remove(KEY_NAME).apply()
        _account.value = null
    }

    private fun saveAccount(account: UserAccount) {
        prefs.edit().putString(KEY_EMAIL, account.email).putString(KEY_NAME, account.displayName).apply()
        _account.value = account
    }

    private fun loadAccount(): UserAccount? =
        prefs.getString(KEY_EMAIL, null)?.let { UserAccount(it, prefs.getString(KEY_NAME, null)) }

    private fun newNonce(): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })

    private companion object {
        const val TAG = "AuthManager"
        const val KEY_EMAIL = "email"
        const val KEY_NAME = "name"
        const val KEY_INTRO = "intro_seen"
    }
}
