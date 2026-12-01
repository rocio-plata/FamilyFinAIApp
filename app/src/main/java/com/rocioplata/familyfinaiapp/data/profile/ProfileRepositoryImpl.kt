package com.rocioplata.familyfinaiapp.data.profile

import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.header.HeaderRepository
import com.rocioplata.familyfinaiapp.domain.profile.ProfileFailure
import com.rocioplata.familyfinaiapp.domain.profile.ProfileRepository
import com.rocioplata.familyfinaiapp.domain.profile.ProfileResult
import com.rocioplata.familyfinaiapp.domain.profile.UserProfile
import kotlinx.coroutines.flow.first

/**
 * Cuenta del usuario (011). No guarda nada propio: el correo se queda en quien lo pide y el nombre visible confirmado por
 * el backend se fija en la cabecera, que es su única copia en el dispositivo (RF-04). Sin conexión no llama (RF-08).
 */
class ProfileRepositoryImpl(
    private val remote: ProfileRemoteDataSource,
    private val header: HeaderRepository,
    private val connectivity: ConnectivityObserver,
) : ProfileRepository {
    override suspend fun load(): ProfileResult<UserProfile> = online {
        remote.profile().also { result ->
            if (result is ProfileResult.Success) header.setDisplayName(result.value.displayName)
        }
    }

    override suspend fun updateDisplayName(name: String): ProfileResult<String> = online {
        remote.updateDisplayName(name).also { result ->
            if (result is ProfileResult.Success) header.setDisplayName(result.value)
        }
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String): ProfileResult<Unit> = online {
        remote.changePassword(currentPassword, newPassword)
    }

    private suspend inline fun <T> online(block: () -> ProfileResult<T>): ProfileResult<T> =
        if (connectivity.isOnline.first()) block() else ProfileResult.Failure(ProfileFailure.Offline)
}
