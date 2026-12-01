package com.rocioplata.familyfinaiapp.data.network

import com.rocioplata.familyfinaiapp.session.RefreshOutcome
import io.ktor.client.call.HttpClientCall
import io.ktor.client.call.save
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException

/** La renovación falló por falta de conexión: los data sources lo tratan como error de red. */
class SessionRefreshOfflineException : IOException("No se pudo renovar la sesión sin conexión")

/** La renovación falló por un error del servidor: los data sources lo tratan como error desconocido. */
class SessionRefreshFailedException : IllegalStateException("No se pudo renovar la sesión")

class SessionAuthConfig {
    /** Token vigente o null sin sesión. Se consulta en cada petición. */
    var accessToken: () -> String? = { null }

    /** Renueva tras un 401 obtenido con el token indicado (RF-06). */
    var refresh: suspend (usedAccessToken: String) -> RefreshOutcome = { RefreshOutcome.SessionEnded }
}

/**
 * Añade el Bearer a cada petición y, ante un 401, renueva una vez y reintenta (RF-06). Si el backend
 * rechaza la renovación, la sesión ya está cerrada y se devuelve el 401 original (RF-07). Nunca
 * registra tokens. Las funciones se resuelven al llamarse, lo que evita el ciclo de construcción
 * entre este cliente y `SessionManager`.
 *
 * Excepción: un 401 con `IDENTITY.INVALID_CREDENTIALS` es la contraseña actual incorrecta al cambiarla
 * (BG-03 de la 011), no un token caducado; se devuelve tal cual, sin renovar ni reintentar (RF-06 de la
 * 011). Para leer su `error` la respuesta se guarda en memoria y quien llamó puede volver a leerla.
 */
val SessionAuth = createClientPlugin("SessionAuth", ::SessionAuthConfig) {
    val accessToken = pluginConfig.accessToken
    val refresh = pluginConfig.refresh

    on(Send) { request ->
        val token = accessToken() ?: return@on proceed(request)
        request.bearer(token)
        val unauthorized = proceed(request)
        if (unauthorized.response.status != HttpStatusCode.Unauthorized) return@on unauthorized
        val call = unauthorized.save()
        if (call.errorCode() == INVALID_CREDENTIALS) return@on call

        when (val outcome = refresh(token)) {
            is RefreshOutcome.Refreshed -> {
                // Un segundo 401 se devuelve tal cual: no se renueva de nuevo.
                request.bearer(outcome.accessToken)
                proceed(request)
            }
            RefreshOutcome.SessionEnded -> call
            is RefreshOutcome.Unavailable ->
                if (outcome.offline) throw SessionRefreshOfflineException() else throw SessionRefreshFailedException()
        }
    }
}

private const val INVALID_CREDENTIALS = "IDENTITY.INVALID_CREDENTIALS"

// Solo se interpreta `error`; `message` no se lee. Un cuerpo vacío o ilegible no tiene código.
private suspend fun HttpClientCall.errorCode(): String? = try {
    Json.parseToJsonElement(response.bodyAsText()).jsonObject["error"]?.jsonPrimitive?.contentOrNull
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

private fun HttpRequestBuilder.bearer(token: String) {
    headers[HttpHeaders.Authorization] = "Bearer $token"
}
