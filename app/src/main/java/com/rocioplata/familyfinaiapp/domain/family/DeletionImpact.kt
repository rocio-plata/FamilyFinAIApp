package com.rocioplata.familyfinaiapp.domain.family

/** Lo que se pierde al eliminar una familia (RF-04 de la 022), contado por el backend en ese momento. */
data class DeletionImpact(
    val movements: Int,
    val budgets: Int,
    val categories: Int,
    val paymentMethods: Int,
    /** Incluye a quien consulta. */
    val members: Int,
    /** Transferencias cuya otra parte se conserva en su familia (RF-08 de la 022). */
    val transfers: Int,
)
