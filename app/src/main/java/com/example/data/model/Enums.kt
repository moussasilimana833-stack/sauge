package com.example.data.model

enum class MedicationForm(
    val labelFr: String,
    val defaultUnitFr: String
) {
    TABLET("Comprimé", "comprimé"),
    SYRUP("Sirop", "ml"),
    DROPS("Gouttes", "goutte"),
    INJECTION("Injection", "dose");

    fun formatQuantity(quantity: String): String {
        val clean = quantity.trim().ifEmpty { "1" }
        val num = clean.replace(',', '.').toDoubleOrNull()
        val plural = num != null && num > 1.0
        val unit = when (this) {
            TABLET -> if (plural) "comprimés" else "comprimé"
            SYRUP -> "ml"
            DROPS -> if (plural) "gouttes" else "goutte"
            INJECTION -> if (plural) "doses" else "dose"
        }
        return "$clean $unit"
    }
}

enum class FrequencyType(val labelFr: String) {
    DAILY("Tous les jours"),
    WEEKLY_DAYS("Certains jours"),
    INTERVAL_DAYS("Tous les X jours")
}

enum class DurationType(val labelFr: String) {
    CONTINUOUS("Traitement continu"),
    DAYS_COUNT("Nombre de jours"),
    END_DATE("Jusqu'à une date")
}

enum class MealInstruction(val labelFr: String, val shortFr: String) {
    NONE("Aucune consigne", ""),
    BEFORE_MEAL("Avant le repas", "Avant repas"),
    WITH_MEAL("Pendant le repas", "Pendant repas"),
    AFTER_MEAL("Après le repas", "Après repas")
}

enum class IntakeStatus(val labelFr: String) {
    TAKEN("Prise"),
    SKIPPED("Ignorée"),
    MISSED("Manquée"),
    PENDING("À venir")
}

enum class ThemeMode(val labelFr: String) {
    SYSTEM("Système"),
    LIGHT("Clair"),
    DARK("Sombre")
}
