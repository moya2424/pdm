package pt.traillink.app.data.remote

import kotlinx.serialization.json.Json
import pt.traillink.app.domain.model.ApiError
import retrofit2.HttpException
import java.io.IOException

object ApiErrors {
    fun userMessage(throwable: Throwable, json: Json): String {
        return when (throwable) {
            is HttpException -> {
                val status = throwable.code()
                val raw = runCatching { throwable.response()?.errorBody()?.string() }.getOrNull()
                val parsed = raw?.let {
                    runCatching { json.decodeFromString(ApiError.serializer(), it) }.getOrNull()
                }
                when {
                    parsed?.error == "invalid credentials" -> "Utilizador ou palavra-passe inválidos."
                    parsed?.error == "username already taken" -> "Este nome de utilizador já existe."
                    parsed?.error == "not a member" -> "Precisas de entrar no grupo primeiro."
                    parsed?.error != null -> parsed.error
                    status == 401 -> "Sessão inválida. Volta a entrar."
                    status == 403 -> "Não tens permissão para esta ação."
                    status == 404 -> "Não encontrámos esse conteúdo."
                    status == 503 -> "Serviço temporariamente indisponível. Tenta novamente."
                    else -> "O servidor respondeu com um erro ($status)."
                }
            }

            is IOException -> "Sem ligação ao servidor. Estás a ver conteúdo guardado no dispositivo."
            else -> throwable.message?.takeIf { it.isNotBlank() }
                ?: "Algo correu mal. Tenta novamente."
        }
    }

    fun isOffline(throwable: Throwable): Boolean = throwable is IOException
}
