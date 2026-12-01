package com.rocioplata.familyfinaiapp.domain.profile

/**
 * Cuenta del usuario de la sesión (011). Nada se guarda en el dispositivo salvo el nombre visible, que vive en la
 * cabecera. Sin conexión, cada operación devuelve [ProfileFailure.Offline] sin llamar al backend. Nunca lanza por red o
 * servidor.
 */
interface ProfileRepository {
    /** Consulta nombre y correo; con éxito también fija el nombre en la cabecera. */
    suspend fun load(): ProfileResult<UserProfile>

    /** Recibe el nombre ya recortado; con éxito devuelve y fija en la cabecera el que guardó el backend. */
    suspend fun updateDisplayName(name: String): ProfileResult<String>

    /** Recibe las contraseñas tal cual, sin recortar. */
    suspend fun changePassword(currentPassword: String, newPassword: String): ProfileResult<Unit>
}
