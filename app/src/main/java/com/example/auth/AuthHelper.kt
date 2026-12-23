package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.cloud.friendlyFirebaseErrorFr
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val FIREBASE_MISSING_MSG =
    "La connexion n'est pas encore configurée dans cet APK (fichier google-services.json manquant)."

fun isFirebaseAvailable(context: Context): Boolean {
    return runCatching {
        FirebaseApp.getApps(context.applicationContext).isNotEmpty() ||
            FirebaseApp.initializeApp(context.applicationContext) != null
    }.getOrDefault(false)
}

internal fun resolveDefaultWebClientId(context: Context): String? {
    val appCtx = context.applicationContext
    return try {
        val resId = appCtx.resources.getIdentifier("default_web_client_id", "string", appCtx.packageName)
        if (resId != 0) appCtx.getString(resId).takeIf { it.isNotBlank() } else null
    } catch (_: Exception) {
        null
    }
}

/**
 * Unwraps ContextWrapper (e.g., Compose AlertDialog / ModalBottomSheet ContextThemeWrapper) to host Activity.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Silent auto sign-in using GetGoogleIdOption (one credential option per request for API 36 safety).
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (!isFirebaseAvailable(context)) {
        onUnauthenticated()
        return
    }
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    val manager = credentialManager ?: run {
        onUnauthenticated()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = manager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption (one credential option per request).
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {}
) {
    if (!isFirebaseAvailable(context)) {
        onAuthError(FIREBASE_MISSING_MSG)
        return
    }
    val manager = credentialManager ?: run {
        onAuthError("La connexion Google n'est pas disponible sur ce téléphone. Utilisez votre e-mail.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Impossible d'ouvrir la connexion Google sur cet écran.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Configuration Google manquante (google-services.json).")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = manager.getCredential(activity, request).credential
            val token = when {
                cred is GoogleIdTokenCredential -> cred.idToken
                cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ->
                    GoogleIdTokenCredential.createFrom(cred.data).idToken
                else -> null
            }
            if (!token.isNullOrBlank()) {
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Type de compte non reconnu. Réessayez.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
            val raw = e.message.orEmpty()
            val isConfigOrBlocked = raw.contains("developer", ignoreCase = true) ||
                raw.contains("10:", ignoreCase = true) ||
                raw.contains("16:", ignoreCase = true) ||
                raw.contains("28436", ignoreCase = true) ||
                raw.contains("blocked", ignoreCase = true) ||
                raw.contains("config", ignoreCase = true)
            val hint = if (isConfigOrBlocked) {
                "Connexion Google refusée par Google Play Services ($raw). Vérifiez l'empreinte SHA-1 de l'APK ou utilisez la connexion par e-mail."
            } else {
                "Connexion Google annulée. Réessayez ou utilisez votre e-mail."
            }
            onAuthCancelled(hint)
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google account available: ${e.message}", e)
            onAuthError("Aucun compte Google trouvé sur ce téléphone. Ajoutez un compte Google ou créez un compte avec votre e-mail.")
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e("Auth", "Credential provider config error", e)
            onAuthError("Services Google Play non disponibles pour la connexion Google sur cet appareil. Utilisez la connexion par e-mail.")
        } catch (e: GetCredentialUnsupportedException) {
            Log.e("Auth", "Credential Manager unsupported on device", e)
            onAuthError("La connexion Google n'est pas prise en charge sur cet appareil. Utilisez votre e-mail.")
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Credential Manager error: ${e.type} - ${e.message}", e)
            val shortType = e.type.substringAfterLast('.').ifBlank { "erreur" }
            onAuthError("Impossible d'ouvrir la connexion Google ($shortType). Vérifiez votre compte Google et internet.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseException) {
            Log.e("Auth", "Firebase Google Sign-In failed", e)
            onAuthError(friendlyFirebaseErrorFr(e))
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError("Connexion impossible. Vérifiez internet et réessayez.")
        }
    }
}

/**
 * Creates a new Firebase Auth account with email & password.
 * Passwords are NEVER stored in Firestore.
 */
fun signUpWithEmailPassword(
    firstName: String,
    lastName: String,
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    context: Context? = null
) {
    if (context != null && !isFirebaseAvailable(context)) {
        onError(FIREBASE_MISSING_MSG)
        return
    }
    val cleanFirst = firstName.trim()
    val cleanLast = lastName.trim()
    val cleanEmail = email.trim()

    scope.launch {
        try {
            val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val fullName = listOf(cleanFirst, cleanLast).filter { it.isNotBlank() }.joinToString(" ")
            if (fullName.isNotBlank()) {
                runCatching {
                    val profileUpdates = userProfileChangeRequest {
                        displayName = fullName
                    }
                    result.user?.updateProfile(profileUpdates)?.await()
                }
            }
            onSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.e("Auth", "Firebase not initialized during sign-up", e)
            onError(FIREBASE_MISSING_MSG)
        } catch (e: Exception) {
            Log.e("Auth", "Email sign-up failed", e)
            onError(friendlyFirebaseErrorFr(e))
        }
    }
}

/**
 * Signs in an existing Firebase Auth user with email & password.
 */
fun signInWithEmailPassword(
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    context: Context? = null
) {
    if (context != null && !isFirebaseAvailable(context)) {
        onError(FIREBASE_MISSING_MSG)
        return
    }
    val cleanEmail = email.trim()
    scope.launch {
        try {
            Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
            onSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.e("Auth", "Firebase not initialized during sign-in", e)
            onError(FIREBASE_MISSING_MSG)
        } catch (e: Exception) {
            Log.e("Auth", "Email sign-in failed", e)
            onError(friendlyFirebaseErrorFr(e))
        }
    }
}

/**
 * Sends a Firebase password reset email.
 */
fun sendPasswordResetEmail(
    email: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    context: Context? = null
) {
    if (context != null && !isFirebaseAvailable(context)) {
        onError(FIREBASE_MISSING_MSG)
        return
    }
    val cleanEmail = email.trim()
    scope.launch {
        try {
            Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
            onSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.e("Auth", "Firebase not initialized during password reset", e)
            onError(FIREBASE_MISSING_MSG)
        } catch (e: Exception) {
            Log.e("Auth", "Password reset failed", e)
            onError(friendlyFirebaseErrorFr(e))
        }
    }
}

/**
 * Safely clears Credential Manager state and signs out inside NonCancellable.
 */
suspend fun performSignOut(
    credentialManager: CredentialManager?,
    beforeSignOut: suspend () -> Unit = {}
) {
    withContext(NonCancellable) {
        try {
            beforeSignOut()
        } catch (e: Exception) {
            Log.w("Auth", "Cleanup before sign-out warning: ${e.message}")
        }
        try {
            credentialManager?.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w("Auth", "Failed to clear credential state: ${e.message}")
        } finally {
            runCatching { Firebase.auth.signOut() }
        }
    }
}
