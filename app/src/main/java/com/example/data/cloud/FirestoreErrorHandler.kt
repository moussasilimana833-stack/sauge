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

fun friendlyFirebaseErrorFr(error: Throwable): String {
    if (error is FirebaseAuthRecentLoginRequiredException) {
        return "Par sécurité, veuillez vous reconnecter avant de supprimer votre compte."
    }
    if (error is FirebaseFirestoreException) {
        return when (error.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Accès refusé. Veuillez vérifier votre connexion à votre compte."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Pas de connexion internet. Vos changements seront synchronisés dès le retour du réseau."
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
            code == "ERROR_WRONG_PASSWORD" || code == "ERROR_INVALID_CREDENTIAL" ->
                "E-mail ou mot de passe incorrect."
            code == "ERROR_USER_NOT_FOUND" ->
                "Aucun compte trouvé avec cet e-mail."
            code == "ERROR_WEAK_PASSWORD" ->
                "Le mot de passe est trop court (6 caractères minimum)."
            code == "ERROR_TOO_MANY_REQUESTS" ->
                "Trop de tentatives. Patientez quelques instants puis réessayez."
            code == "ERROR_OPERATION_NOT_ALLOWED" ||
                raw.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
                raw.contains("operation-not-allowed", ignoreCase = true) ->
                "La connexion par e-mail et mot de passe n'est pas encore activée dans Firebase. Activez-la dans Authentication → Sign-in method → E-mail/Mot de passe."
            code == "ERROR_NETWORK_REQUEST_FAILED" ->
                "Vérifiez votre connexion internet et réessayez."
            code == "ERROR_USER_DISABLED" ->
                "Ce compte a été désactivé."
            code == "ERROR_REQUIRES_RECENT_LOGIN" ->
                "Par sécurité, reconnectez-vous avant de supprimer votre compte."
            else -> "Impossible de vous connecter. Vérifiez vos informations et réessayez."
        }
    }
    val msg = error.message.orEmpty()
    if (msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
        msg.contains("operation is not allowed", ignoreCase = true)
    ) {
        return "La connexion par e-mail et mot de passe n'est pas encore activée dans Firebase. Activez-la dans Authentication → Sign-in method → E-mail/Mot de passe."
    }
    if (msg.contains("network", ignoreCase = true) || msg.contains("offline", ignoreCase = true)) {
        return "Vérifiez votre connexion internet et réessayez."
    }
    return "Une erreur est survenue. Veuillez réessayer."
}
