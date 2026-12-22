package com.example.data.cloud

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun isOfflineFirestoreError(error: Throwable?): Boolean {
    if (error == null) return false
    val fsError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (fsError != null) {
        return fsError.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
            fsError.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
    }
    val msg = error.message.orEmpty()
    return msg.contains("offline", ignoreCase = true) ||
        msg.contains("network", ignoreCase = true) ||
        msg.contains("unable to resolve host", ignoreCase = true)
}

fun friendlyFirebaseErrorFr(error: Throwable): String {
    if (error is FirebaseAuthRecentLoginRequiredException) {
        return "Par sécurité, veuillez vous reconnecter avant de supprimer votre compte."
    }
    val fsError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (fsError != null) {
        return when (fsError.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Accès refusé par la base de données. Reconnectez-vous et réessayez."
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Pas de connexion internet. Vos changements sont gardés et seront synchronisés dès le retour du réseau."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "Base de données Firestore introuvable ou non configurée."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Session expirée. Reconnectez-vous pour synchroniser vos données."
            FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                "La base de données n'est pas encore prête. Réessayez dans un instant."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Limite quotidienne de sauvegarde atteinte. Réessayez demain."
            else -> "Impossible de synchroniser vos données pour le moment."
        }
    }
    if (error is FirebaseAuthException) {
        val code = error.errorCode
        val raw = error.message.orEmpty()
        return when {
            code == "ERROR_EMAIL_ALREADY_IN_USE" ->
                "Un compte existe déjà avec cet e-mail. Essayez de vous connecter."
            code == "ERROR_INVALID_EMAIL" ->
                "L'adresse e-mail n'est pas valide."
            code == "ERROR_WRONG_PASSWORD" ||
                code == "ERROR_INVALID_CREDENTIAL" ||
                code == "ERROR_INVALID_LOGIN_CREDENTIALS" ||
                code == "INVALID_LOGIN_CREDENTIALS" ->
                "E-mail ou mot de passe incorrect."
            code == "ERROR_USER_NOT_FOUND" ->
                "Aucun compte trouvé avec cet e-mail."
            code == "ERROR_WEAK_PASSWORD" ->
                "Le mot de passe est trop court (6 caractères minimum)."
            code == "ERROR_TOO_MANY_REQUESTS" ->
                "Trop de tentatives. Patientez quelques instants puis réessayez."
            code == "ERROR_OPERATION_NOT_ALLOWED" ||
                code == "ERROR_ADMIN_ONLY_OPERATION" ||
                raw.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
                raw.contains("operation-not-allowed", ignoreCase = true) ||
                raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ->
                "La connexion par e-mail/mot de passe n'est pas encore activée sur Firebase (Console Firebase → Authentication → Sign-in method → Adresse e-mail/Mot de passe). Vous pouvez utiliser « Continuer avec Google » juste en dessous."
            code == "ERROR_NETWORK_REQUEST_FAILED" ->
                "Vérifiez votre connexion internet et réessayez."
            code == "ERROR_USER_DISABLED" ->
                "Ce compte a été désactivé."
            code == "ERROR_REQUIRES_RECENT_LOGIN" ->
                "Par sécurité, reconnectez-vous avant de supprimer votre compte."
            else -> "Impossible de vous connecter ($code). Vérifiez vos informations et réessayez."
        }
    }
    val msg = error.message.orEmpty()
    if (msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
        msg.contains("operation is not allowed", ignoreCase = true) ||
        msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true)
    ) {
        return "La connexion par e-mail/mot de passe n'est pas encore activée sur Firebase (Console Firebase → Authentication → Sign-in method → Adresse e-mail/Mot de passe). Vous pouvez utiliser « Continuer avec Google » juste en dessous."
    }
    if (msg.contains("Default FirebaseApp is not initialized", ignoreCase = true)) {
        return "Firebase n'est pas configuré dans cet APK (fichier google-services.json manquant)."
    }
    if (msg.contains("network", ignoreCase = true) || msg.contains("offline", ignoreCase = true)) {
        return "Vérifiez votre connexion internet et réessayez."
    }
    return "Une erreur est survenue. Veuillez réessayer."
}
