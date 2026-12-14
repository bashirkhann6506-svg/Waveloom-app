package com.waveloom.studio.ui.editor

import com.waveloom.studio.core.audio.AudioPlayerController
import com.waveloom.studio.core.model.AspectRatio
import com.waveloom.studio.core.model.BeatSettings
import com.waveloom.studio.core.model.DefaultTemplate
import com.waveloom.studio.core.model.HistoryManager
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.ProjectState
import com.waveloom.studio.core.model.SpectrumSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

class EditorController(
    val audioController: AudioPlayerController
) {
    private val history = HistoryManager()

    private val _projectState = MutableStateFlow(DefaultTemplate.create())
    val projectState: StateFlow<ProjectState> = _projectState.asStateFlow()

    private val _selectedLayerId = MutableStateFlow<String?>(
        _projectState.value.layers.firstOrNull { it is LayerNode.ImageLayer && it.role.name == "COVER" }?.id
            ?: _projectState.value.layers.firstOrNull()?.id
    )
    val selectedLayerId: StateFlow<String?> = _selectedLayerId.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    init {
        syncAudioSettings(_projectState.value)
    }

    fun selectLayer(layerId: String?) {
        _selectedLayerId.value = layerId
    }

    fun setAspectRatio(aspectRatio: AspectRatio) {
        applyDiscrete { it.copy(aspectRatio = aspectRatio) }
    }

    fun addLayer(layer: LayerNode) {
        applyDiscrete { it.copy(layers = it.layers + layer) }
        _selectedLayerId.value = layer.id
    }

    fun deleteLayer(layerId: String) {
        applyDiscrete { state ->
            state.copy(layers = state.layers.filterNot { it.id == layerId })
        }
        if (_selectedLayerId.value == layerId) {
            _selectedLayerId.value = _projectState.value.layers.lastOrNull()?.id
        }
    }

    fun moveLayer(fromIndex: Int, toIndex: Int) {
        val list = _projectState.value.layers
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        applyDiscrete { state ->
            val mutable = state.layers.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            state.copy(layers = mutable)
        }
    }

    fun updateLayerDiscrete(updated: LayerNode) {
        applyDiscrete { state ->
            state.copy(layers = state.layers.map { if (it.id == updated.id) updated else it })
        }
    }

    fun beginContinuousEdit() {
        history.beginTransaction(_projectState.value)
    }

    fun updateLayerLive(transform: (LayerNode) -> LayerNode, targetLayerId: String? = _selectedLayerId.value) {
        val id = targetLayerId ?: return
        _projectState.update { state ->
            state.copy(
                layers = state.layers.map { if (it.id == id) transform(it) else it }
            )
        }
    }

    fun updateSpectrumLive(transform: (SpectrumSettings) -> SpectrumSettings) {
        _projectState.update { state ->
            val next = transform(state.spectrumSettings).clamped()
            audioController.updateSpectrumSettings { next }
            state.copy(spectrumSettings = next)
        }
    }

    fun updateSpectrumDiscrete(transform: (SpectrumSettings) -> SpectrumSettings) {
        applyDiscrete { state ->
            state.copy(spectrumSettings = transform(state.spectrumSettings).clamped())
        }
    }

    fun updateBeatLive(transform: (BeatSettings) -> BeatSettings) {
        _projectState.update { state ->
            val next = transform(state.beatSettings).clamped()
            audioController.updateBeatSettings { next }
            state.copy(beatSettings = next)
        }
    }

    fun updateBeatDiscrete(transform: (BeatSettings) -> BeatSettings) {
        applyDiscrete { state ->
            state.copy(beatSettings = transform(state.beatSettings).clamped())
        }
    }

    fun commitContinuousEdit() {
        history.commitTransaction(_projectState.value)
        refreshHistoryFlags()
    }

    fun applyTransformGesture(
        dxNdc: Float,
        dyNdc: Float,
        zoomFactor: Float,
        rotationDeltaDeg: Float
    ) {
        val id = _selectedLayerId.value ?: return
        history.beginTransaction(_projectState.value)
        _projectState.update { state ->
            state.copy(
                layers = state.layers.map { layer ->
                    if (layer.id != id) {
                        layer
                    } else {
                        val nextX = (layer.x + dxNdc).coerceIn(-1.5f, 1.5f)
                        val nextY = (layer.y + dyNdc).coerceIn(-1.5f, 1.5f)
                        val nextScale = (layer.scale * zoomFactor).coerceIn(0.1f, 3.5f)
                        val nextRot = normalizeDegrees(layer.rotationDeg + rotationDeltaDeg)
                        layer.withTransform(
                            x = nextX,
                            y = nextY,
                            scale = nextScale,
                            rotationDeg = nextRot
                        )
                    }
                }
            )
        }
    }

    fun hitTestAndSelect(ndcX: Float, ndcY: Float) {
        val layers = _projectState.value.layers
        val aspect = _projectState.value.aspectRatio.ratio

        // Search foreground layers top-to-bottom first
        for (i in layers.indices.reversed()) {
            val layer = layers[i]
            if (!layer.visible) continue
            if (layer is LayerNode.ImageLayer && layer.role.name == "BACKGROUND") continue
            if (layer is LayerNode.EffectLayer) continue

            val (halfW, halfH) = when (layer) {
                is LayerNode.ImageLayer -> (0.55f * layer.scale / aspect) to (0.55f * layer.scale)
                is LayerNode.VisualizerLayer -> (layer.width * 0.55f * layer.scale) to (layer.height * 0.7f * layer.scale)
                is LayerNode.TextLayer -> (0.45f * layer.scale) to (0.16f * layer.scale)
                is LayerNode.EffectLayer -> 0f to 0f
            }

            if (abs(ndcX - layer.x) <= halfW.coerceAtLeast(0.18f) &&
                abs(ndcY - layer.y) <= halfH.coerceAtLeast(0.16f)
            ) {
                _selectedLayerId.value = layer.id
                return
            }
        }
    }

    fun replaceProjectState(newState: ProjectState, clearHistory: Boolean = false) {
        if (clearHistory) {
            history.clear()
        } else {
            history.recordDiscreteChange(_projectState.value, newState)
        }
        _projectState.value = newState
        _selectedLayerId.value = newState.layers.lastOrNull()?.id
        syncAudioSettings(newState)
        refreshHistoryFlags()
    }

    fun undo() {
        val prev = history.undo(_projectState.value) ?: return
        _projectState.value = prev
        if (prev.layers.none { it.id == _selectedLayerId.value }) {
            _selectedLayerId.value = prev.layers.lastOrNull()?.id
        }
        syncAudioSettings(prev)
        refreshHistoryFlags()
    }

    fun redo() {
        val next = history.redo(_projectState.value) ?: return
        _projectState.value = next
        if (next.layers.none { it.id == _selectedLayerId.value }) {
            _selectedLayerId.value = next.layers.lastOrNull()?.id
        }
        syncAudioSettings(next)
        refreshHistoryFlags()
    }

    private fun applyDiscrete(transform: (ProjectState) -> ProjectState) {
        val prev = _projectState.value
        val next = transform(prev)
        if (prev == next) return
        history.recordDiscreteChange(prev, next)
        _projectState.value = next
        syncAudioSettings(next)
        refreshHistoryFlags()
    }

    private fun syncAudioSettings(state: ProjectState) {
        audioController.updateSpectrumSettings { state.spectrumSettings }
        audioController.updateBeatSettings { state.beatSettings }
    }

    private fun refreshHistoryFlags() {
        _canUndo.value = history.canUndo
        _canRedo.value = history.canRedo
    }

    private fun normalizeDegrees(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }
}

fun LayerNode.withTransform(
    x: Float = this.x,
    y: Float = this.y,
    scale: Float = this.scale,
    rotationDeg: Float = this.rotationDeg
): LayerNode = when (this) {
    is LayerNode.ImageLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    is LayerNode.VisualizerLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    is LayerNode.TextLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    is LayerNode.EffectLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
}

fun LayerNode.withVisible(visible: Boolean): LayerNode = when (this) {
    is LayerNode.ImageLayer -> copy(visible = visible)
    is LayerNode.VisualizerLayer -> copy(visible = visible)
    is LayerNode.TextLayer -> copy(visible = visible)
    is LayerNode.EffectLayer -> copy(visible = visible)
}
