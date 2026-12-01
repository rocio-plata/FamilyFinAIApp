package com.rocioplata.familyfinaiapp.data.profile

import com.rocioplata.familyfinaiapp.domain.profile.ProfileFailure
import com.rocioplata.familyfinaiapp.domain.profile.ProfileResult
import com.rocioplata.familyfinaiapp.domain.profile.UserProfile
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.io.IOException

/**
 * Endpoints de la cuenta (`docs/backend/api-contract.md` §3.2). [client] es el cliente autenticado: añade el Bearer y
 * renueva la sesión por su cuenta, salvo ante la contraseña actual incorrecta (BG-03 de la 011). Nunca lanza por red o
 * servidor; relanza la cancelación. Solo se interpreta `error`: `message` no se lee ni se registra.
 */
class ProfileRemoteDataSource(
    private val client: HttpClient,
    private val baseUrl: String,
) {
    suspend fun profile(): ProfileResult<UserProfile> =
        send(HttpStatusCode.OK, { client.get(url("/me/profile")) { applyTimeouts() } }) { dto: ProfileDto ->
            UserProfile(dto.email, dto.displayName)
        }

    suspend fun updateDisplayName(name: String): ProfileResult<String> =
        send(HttpStatusCode.OK, { client.patch(url("/me/display-name")) { jsonBody(DisplayNameRequest(name)) } }) {
            dto: DisplayNameDto ->
            dto.displayName
        }

    suspend fun changePassword(currentPassword: String, newPassword: String): ProfileResult<Unit> =
        when (val call = call(HttpStatusCode.NoContent) {
            client.patch(url("/me/password")) { jsonBody(PasswordRequest(currentPassword, newPassword)) }
        }) {
            is ProfileResult.Failure -> call
            is ProfileResult.Success -> ProfileResult.Success(Unit)
        }

    private fun url(path: String) = "${baseUrl.trimEnd('/')}$path"

    private fun HttpRequestBuilder.applyTimeouts() {
        timeout {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

    private inline fun <reified B : Any> HttpRequestBuilder.jsonBody(body: B) {
        applyTimeouts()
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private suspend inline fun <reified D, T> send(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
        map: (D) -> T,
    ): ProfileResult<T> {
        val response = when (val call = call(expected, request)) {
            is ProfileResult.Failure -> return call
            is ProfileResult.Success -> call.value
        }
        return try {
            ProfileResult.Success(map(response.body<D>()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProfileResult.Failure(ProfileFailure.Unknown)
        }
    }

    private suspend inline fun call(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
    ): ProfileResult<HttpResponse> {
        val response = try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            // Una espera excesiva es un error genérico con reintento, distinto de no tener conexión (como en auth).
            return ProfileResult.Failure(ProfileFailure.Unknown)
        } catch (e: ConnectTimeoutException) {
            return ProfileResult.Failure(ProfileFailure.Unknown)
        } catch (e: SocketTimeoutException) {
            return ProfileResult.Failure(ProfileFailure.Unknown)
        } catch (e: IOException) {
            return ProfileResult.Failure(ProfileFailure.Network)
        } catch (e: Exception) {
            return ProfileResult.Failure(ProfileFailure.Unknown)
        }
        return if (response.status == expected) {
            ProfileResult.Success(response)
        } else {
            ProfileResult.Failure(failureOf(response))
        }
    }

    private suspend fun failureOf(response: HttpResponse): ProfileFailure {
        val code = try {
            response.body<ErrorDto>().error
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return when (code) {
            "IDENTITY.INVALID_DISPLAY_NAME" -> ProfileFailure.InvalidDisplayName
            "IDENTITY.INVALID_CREDENTIALS" -> ProfileFailure.WrongCurrentPassword
            "IDENTITY.WEAK_PASSWORD" -> ProfileFailure.WeakPassword
            // `IDENTITY.USER_NOT_FOUND` (BG-04) y una sesión que terminó al renovar se tratan como error genérico: el
            // cierre de la sesión ya lo gestiona `SessionManager`.
            else -> ProfileFailure.Unknown
        }
    }

    @Serializable
    private data class ProfileDto(val email: String, val displayName: String)

    @Serializable
    private data class DisplayNameRequest(val displayName: String)

    @Serializable
    private data class DisplayNameDto(val displayName: String)

    // `internal` para comprobar en los tests que `toString()` no muestra las contraseñas.
    @Serializable
    internal data class PasswordRequest(val currentPassword: String, val newPassword: String) {
        override fun toString() = "PasswordRequest"
    }

    @Serializable
    private data class ErrorDto(val error: String? = null)

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val REQUEST_TIMEOUT_MS = 15_000L
    }
}
