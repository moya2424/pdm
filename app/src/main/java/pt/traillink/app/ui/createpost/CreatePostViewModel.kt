package pt.traillink.app.ui.createpost

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.traillink.app.data.hardware.ImageStore
import pt.traillink.app.data.repository.ActionResult
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.CreatePostRequest
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.Visibility
import java.io.File

data class CreatePostUiState(
    val trails: List<Trail> = emptyList(),
    val selectedTrailId: String? = null,
    val type: PostType = PostType.PHOTO,
    val visibility: Visibility = Visibility.PUBLIC,
    val caption: String = "",
    val imageUrl: String = "",
    val processingImage: Boolean = false,
    val loadingTrails: Boolean = true,
    val publishing: Boolean = false,
    val error: String? = null,
    val createdPostId: String? = null,
) {
    val selectedTrail: Trail? get() = trails.firstOrNull { it.id == selectedTrailId }
}

class CreatePostViewModel(
    private val repository: TrailLinkRepository,
    private val imageStore: ImageStore,
    initialTrailId: String?,
) : ViewModel() {
    private val _state = MutableStateFlow(CreatePostUiState(selectedTrailId = initialTrailId))
    val state: StateFlow<CreatePostUiState> = _state.asStateFlow()

    init {
        loadTrails()
    }

    fun loadTrails() {
        viewModelScope.launch {
            _state.update { it.copy(loadingTrails = true) }
            when (val result = repository.getAllTrails()) {
                is LoadResult.Success -> _state.update { current ->
                    val me = repository.currentUser
                    val joined = result.data.filter { trail -> me != null && me.id in trail.joiners }
                    val selected = current.selectedTrailId?.takeIf { id ->
                        result.data.any { it.id == id }
                    } ?: (joined.firstOrNull() ?: result.data.firstOrNull())?.id
                    current.copy(
                        loadingTrails = false,
                        trails = result.data,
                        selectedTrailId = selected,
                    )
                }
                is LoadResult.Error -> _state.update {
                    it.copy(loadingTrails = false, error = result.message)
                }
            }
        }
    }

    fun selectTrail(id: String) = _state.update { current ->
        val trail = current.trails.firstOrNull { it.id == id }
        val me = repository.currentUser
        val isJoined = trail != null && me != null && me.id in trail.joiners
        current.copy(
            selectedTrailId = id,
            visibility = if (current.visibility == Visibility.GROUP && !isJoined) {
                Visibility.PUBLIC
            } else {
                current.visibility
            },
            error = null,
        )
    }

    fun setType(type: PostType) = _state.update {
        it.copy(type = type, error = null)
    }

    fun setVisibility(visibility: Visibility) {
        val me = repository.currentUser
        val trail = _state.value.selectedTrail
        if (visibility == Visibility.GROUP && (trail == null || me == null || me.id !in trail.joiners)) {
            _state.update {
                it.copy(
                    error = "Para publicar só no grupo, junta-te primeiro ao trilho.",
                )
            }
            return
        }
        _state.update { it.copy(visibility = visibility, error = null) }
    }

    fun setCaption(value: String) = _state.update {
        it.copy(caption = value.take(700), error = null)
    }

    fun acceptCameraFile(file: File?) {
        if (file == null) return
        processImage {
            val data = imageStore.fileToDataUrl(file)
            imageStore.delete(file)
            data
        }
    }

    fun acceptGalleryUri(uri: Uri) {
        processImage {
            val file = imageStore.copyFromGallery(uri)
            val data = imageStore.fileToDataUrl(file ?: return@processImage null)
            imageStore.delete(file)
            data
        }
    }

    private fun processImage(block: suspend () -> String?) {
        viewModelScope.launch {
            _state.update { it.copy(processingImage = true, error = null) }
            val data = withContext(Dispatchers.IO) { runCatching { block() }.getOrNull() }
            _state.update {
                it.copy(
                    processingImage = false,
                    imageUrl = data ?: it.imageUrl,
                    error = if (data == null) {
                        "Não foi possível preparar essa imagem. Tenta outra."
                    } else {
                        null
                    },
                )
            }
        }
    }

    fun clearImage() = _state.update { it.copy(imageUrl = "") }

    fun publish() {
        val current = _state.value
        if (current.publishing) return
        val trail = current.selectedTrail
        if (trail == null) {
            _state.update { it.copy(error = "Escolhe o trilho a que este momento pertence.") }
            return
        }
        if (current.type != PostType.NOTE && current.imageUrl.isBlank()) {
            _state.update { it.copy(error = "Adiciona uma foto para publicar este momento.") }
            return
        }
        if (current.type == PostType.NOTE && current.caption.isBlank()) {
            _state.update { it.copy(error = "Escreve a nota que queres partilhar.") }
            return
        }
        val me = repository.currentUser
        if (current.visibility == Visibility.GROUP && (me == null || me.id !in trail.joiners)) {
            _state.update {
                it.copy(error = "Só membros do trilho podem publicar para o grupo. Junta-te primeiro.")
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(publishing = true, error = null) }
            when (
                val result = repository.createPost(
                    CreatePostRequest(
                        trailId = trail.id,
                        type = current.type,
                        imageUrl = current.imageUrl,
                        caption = current.caption.trim(),
                        visibility = current.visibility,
                    ),
                )
            ) {
                is ActionResult.Ok -> _state.update {
                    it.copy(publishing = false, createdPostId = result.data.id)
                }
                is ActionResult.Error -> _state.update {
                    it.copy(publishing = false, error = result.message)
                }
            }
        }
    }

    companion object {
        fun factory(
            repository: TrailLinkRepository,
            imageStore: ImageStore,
            initialTrailId: String?,
        ) = viewModelFactory {
            initializer { CreatePostViewModel(repository, imageStore, initialTrailId) }
        }
    }
}
