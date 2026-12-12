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
                val translated = parsed?.error?.let { serverMessages[it] }
                when {
                    translated != null -> translated
                    parsed?.error == "service_unavailable" -> "Serviço temporariamente indisponível. Tenta novamente."
                    parsed?.error != null && status != 401 -> parsed.error
                    status == 401 -> "A tua sessão expirou. Volta a entrar."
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

    /** Portuguese text for the errors the services return. */
    private val serverMessages = mapOf(
        "invalid credentials" to "Utilizador ou palavra-passe inválidos.",
        "username already taken" to "Este nome de utilizador já existe.",
        "not a member" to "Precisas de entrar no grupo primeiro.",
        "forbidden" to "Não tens permissão para esta ação.",
        "authentication required" to "Inicia sessão para continuar.",
        "invalid email" to "O email não é válido.",
        "password must have at least 6 characters" to "A palavra-passe tem de ter pelo menos 6 caracteres.",
        "username must have 3-30 letters, digits, \"_\" or \".\"" to
            "O nome de utilizador deve ter 3 a 30 letras, números, \"_\" ou \".\".",
        "trail not found" to "Este trilho já não existe.",
        "post not found" to "Este momento já não existe.",
        "user not found" to "Utilizador não encontrado.",
        "conversation not found" to "Conversa não encontrada.",
        "join the trail before opening its group" to "Junta-te ao trilho para abrir o grupo.",
        "join the trail before joining its group" to "Junta-te ao trilho para entrar no grupo.",
        "join the trail group before posting to it" to "Só membros do trilho podem publicar para o grupo.",
        "the creator removed you from this group" to "O criador removeu-te deste grupo.",
        "only friends of the creator can join this group" to
            "Este grupo é só para amigos: só quem o criador segue pode entrar.",
        "broadcast mode: only the creator can post" to "Grupo de anúncios: só o criador pode publicar.",
        "only the creator can add members" to "Só o criador pode adicionar membros.",
        "only the creator can remove members" to "Só o criador pode remover membros.",
        "only the creator can change permissions" to "Só o criador pode mudar as permissões.",
        "the creator cannot be removed" to "O criador não pode ser removido.",
        "cannot follow yourself" to "Não te podes seguir a ti próprio.",
        "message too long" to "A mensagem é demasiado longa.",
        "comment too long" to "O comentário é demasiado longo.",
        "photos and stories need an image" to "Adiciona uma foto para publicar este momento.",
        "a note needs text" to "Escreve a nota que queres partilhar.",
    )
}
