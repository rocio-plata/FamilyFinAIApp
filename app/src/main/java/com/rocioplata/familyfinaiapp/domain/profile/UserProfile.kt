package com.rocioplata.familyfinaiapp.domain.profile

/** Datos de la cuenta que muestra «Perfil» (RF-02 de la 011). El correo solo vive en memoria. */
data class UserProfile(
    val email: String,
    val displayName: String,
) {
    override fun toString() = "UserProfile"
}
