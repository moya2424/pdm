package pt.traillink.app.ui.createtrail

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.traillink.app.data.hardware.ImageStore
import pt.traillink.app.data.hardware.LocationTracker
import pt.traillink.app.data.hardware.RouteRecordingController
import pt.traillink.app.data.repository.ActionResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.GeoUtils
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.CreateTrailRequest
import pt.traillink.app.domain.model.Difficulty
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.domain.model.Waypoint
import java.io.File

data class CreateTrailUiState(
    val name: String = "",
    val area: String = "",
    val description: String = "",
    val elevationInput: String = "",
    val category: Category = Category.HIKING,
    val difficulty: Difficulty = Difficulty.MODERATE,
    val permission: Permission = Permission.OPEN,
    val waypoints: List<Waypoint> = emptyList(),
    val coverUrl: String = "",
    val processingImage: Boolean = false,
    val locating: Boolean = false,
    val recording: Boolean = false,
    val currentLocation: Pair<Double, Double>? = null,
    val submitting: Boolean = false,
    val error: String? = null,
    val createdTrailId: String? = null,
) {
    val distanceKm: Double get() = GeoUtils.pathDistanceKm(waypoints)
    val hasRoute: Boolean get() = waypoints.size >= 2
}

class CreateTrailViewModel(
    private val repository: TrailLinkRepository,
    private val imageStore: ImageStore,
    private val locationTracker: LocationTracker,
    private val routeRecording: RouteRecordingController = RouteRecordingController(null),
) : ViewModel() {
    private val _state = MutableStateFlow(CreateTrailUiState())
    val state: StateFlow<CreateTrailUiState> = _state.asStateFlow()

    private var recordingJob: Job? = null

    init {
        // The route is recorded by RouteRecordingService (foreground, screen off). This
        // screen mirrors its state, also when it is reopened during a recording.
        recordingJob = viewModelScope.launch {
            routeRecording.recorder.state.collect { recording ->
                _state.update { current ->
                    when {
                        recording.active -> current.copy(
                            recording = true,
                            waypoints = normalise(recording.points),
                            currentLocation = recording.currentLocation ?: current.currentLocation,
                        )
                        current.recording -> current.copy(
                            recording = false,
                            error = recording.error ?: current.error,
                        )
                        else -> current
                    }
                }
                if (recording.error != null) routeRecording.recorder.consumeError()
            }
        }
    }

    fun setName(value: String) = _state.update { it.copy(name = value.take(80), error = null) }
    fun setArea(value: String) = _state.update { it.copy(area = value.take(70), error = null) }
    fun setDescription(value: String) = _state.update {
        it.copy(description = value.take(1_200), error = null)
    }

    fun setElevation(value: String) = _state.update {
        it.copy(elevationInput = value.filter(Char::isDigit).take(5), error = null)
    }

    fun setCategory(category: Category) = _state.update { it.copy(category = category) }
    fun setDifficulty(difficulty: Difficulty) = _state.update { it.copy(difficulty = difficulty) }
    fun setPermission(permission: Permission) = _state.update {
        it.copy(permission = permission, error = null)
    }

    /** Adds a point from a map tap or from the device GPS. */
    fun addWaypoint(lat: Double, lng: Double) {
        _state.update { current ->
            val last = current.waypoints.lastOrNull()
            val tooClose = last != null &&
                GeoUtils.haversineKm(last.lat, last.lng, lat, lng) < 0.01
            if (tooClose) {
                current.copy(error = "Esse ponto está demasiado perto do anterior.")
            } else if (current.waypoints.size >= 250) {
                current.copy(error = "O percurso já tem o máximo de 250 pontos.")
            } else {
                current.copy(
                    waypoints = normalise(current.waypoints + Waypoint(0, lat, lng)),
                    error = null,
                )
            }
        }
        syncRecorder()
    }

    fun removeLastWaypoint() {
        _state.update { current ->
            current.copy(waypoints = normalise(current.waypoints.dropLast(1)), error = null)
        }
        syncRecorder()
    }

    /** Keeps the background recording in step with points edited by hand. */
    private fun syncRecorder() {
        if (_state.value.recording) routeRecording.recorder.replacePoints(_state.value.waypoints)
    }

    fun clearWaypoints() {
        stopRecording()
        _state.update { it.copy(waypoints = emptyList(), error = null) }
    }

    fun addCurrentLocation() {
        if (!locationTracker.hasLocationPermission()) {
            _state.update { it.copy(error = "Dá permissão de localização para usar o GPS.") }
            return
        }
        if (_state.value.locating) return
        viewModelScope.launch {
            _state.update { it.copy(locating = true, error = null) }
            val sample = locationTracker.currentLocation()
            if (sample == null) {
                _state.update {
                    it.copy(
                        locating = false,
                        error = "Não foi possível obter a localização. Verifica se o GPS está ligado.",
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        locating = false,
                        currentLocation = sample.lat to sample.lng,
                    )
                }
                addWaypoint(sample.lat, sample.lng)
            }
        }
    }

    fun locateMe() {
        if (!locationTracker.hasLocationPermission()) {
            _state.update { it.copy(error = "Dá permissão de localização para usar o GPS.") }
            return
        }
        if (_state.value.locating) return
        viewModelScope.launch {
            _state.update { it.copy(locating = true, error = null) }
            val sample = locationTracker.currentLocation()
            _state.update {
                it.copy(
                    locating = false,
                    currentLocation = sample?.let { point -> point.lat to point.lng }
                        ?: it.currentLocation,
                    error = if (sample == null) {
                        "Não foi possível obter a localização. Verifica se o GPS está ligado."
                    } else {
                        null
                    },
                )
            }
        }
    }

    /**
     * Records a live GPS track while the walk is happening, in a foreground service so
     * it continues with the screen off. The filtering rules (GPS only, accuracy,
     * impossible jumps for the elapsed time, 12 m minimum step) are in
     * [pt.traillink.app.domain.RouteFilter].
     */
    fun startRecording() {
        if (_state.value.recording) return
        if (!locationTracker.hasLocationPermission()) {
            _state.update { it.copy(error = "Dá permissão de localização para gravar o percurso.") }
            return
        }
        _state.update { it.copy(error = null) }
        routeRecording.start(_state.value.waypoints)
    }

    fun stopRecording() {
        if (_state.value.recording || routeRecording.recorder.state.value.active) {
            routeRecording.stop()
        }
        _state.update { it.copy(recording = false) }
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

    fun clearImage() = _state.update { it.copy(coverUrl = "") }

    private fun processImage(block: suspend () -> String?) {
        viewModelScope.launch {
            _state.update { it.copy(processingImage = true, error = null) }
            val data = withContext(Dispatchers.IO) { runCatching { block() }.getOrNull() }
            _state.update {
                it.copy(
                    processingImage = false,
                    coverUrl = data ?: it.coverUrl,
                    error = if (data == null) {
                        "Não foi possível preparar essa imagem. Tenta outra."
                    } else {
                        null
                    },
                )
            }
        }
    }

    fun createTrail() {
        val current = _state.value
        if (current.submitting) return
        when {
            current.name.isBlank() -> {
                _state.update { it.copy(error = "Dá um nome ao trilho.") }
                return
            }
            current.area.isBlank() -> {
                _state.update { it.copy(error = "Indica a zona onde fica o trilho.") }
                return
            }
            current.waypoints.size < 2 -> {
                _state.update {
                    it.copy(error = "Marca pelo menos o início e o fim do percurso no mapa.")
                }
                return
            }
        }

        stopRecording()
        viewModelScope.launch {
            _state.update { it.copy(submitting = true, error = null) }
            val request = CreateTrailRequest(
                name = current.name.trim(),
                area = current.area.trim(),
                category = current.category,
                difficulty = current.difficulty,
                description = current.description.trim(),
                waypoints = current.waypoints,
                permission = current.permission,
                elevationGainM = current.elevationInput.toIntOrNull() ?: 0,
                coverUrl = current.coverUrl,
            )
            when (val result = repository.createTrail(request)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(submitting = false, createdTrailId = result.data.id)
                }
                is ActionResult.Error -> _state.update {
                    it.copy(submitting = false, error = result.message)
                }
            }
        }
    }

    private fun normalise(points: List<Waypoint>): List<Waypoint> =
        points.mapIndexed { index, waypoint ->
            waypoint.copy(
                index = index,
                label = when {
                    index == 0 && points.size == 1 -> "Início"
                    index == 0 -> "Início"
                    index == points.lastIndex -> "Fim"
                    else -> "Ponto ${index + 1}"
                },
            )
        }

    override fun onCleared() {
        // Leaving the screen does not stop the service: the walk keeps being recorded
        // and the screen picks it up again when reopened (or via the notification).
        recordingJob?.cancel()
    }

    companion object {
        fun factory(
            repository: TrailLinkRepository,
            imageStore: ImageStore,
            locationTracker: LocationTracker,
            routeRecording: RouteRecordingController,
        ) = viewModelFactory {
            initializer { CreateTrailViewModel(repository, imageStore, locationTracker, routeRecording) }
        }
    }
}
