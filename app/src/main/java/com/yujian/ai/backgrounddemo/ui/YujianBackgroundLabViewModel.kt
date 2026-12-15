package com.yujian.ai.backgrounddemo.ui

import androidx.lifecycle.ViewModel
import com.yujian.ai.backgrounddemo.model.EffectiveRenderer
import com.yujian.ai.backgrounddemo.model.PerformanceSnapshot
import com.yujian.ai.backgrounddemo.model.SeedMode
import com.yujian.ai.backgrounddemo.model.StaticBackgroundMode
import com.yujian.ai.backgrounddemo.model.StaticBackgroundParticipation
import com.yujian.ai.backgrounddemo.model.Tab03Version
import com.yujian.ai.backgrounddemo.model.Tab04LifecycleState
import com.yujian.ai.backgrounddemo.model.Tab04PerformanceSnapshot
import com.yujian.ai.backgrounddemo.model.Tab04QualityState
import com.yujian.ai.backgrounddemo.model.Tab04RenderState
import com.yujian.ai.backgrounddemo.model.Tab04RendererIdentity
import com.yujian.ai.backgrounddemo.model.Tab04SceneParams
import com.yujian.ai.backgrounddemo.model.Water3DDebugMode
import com.yujian.ai.backgrounddemo.model.WaterRenderParameters
import com.yujian.ai.backgrounddemo.model.WaterTabId
import com.yujian.ai.backgrounddemo.scene3d.WaterSceneParams
import com.yujian.ai.backgrounddemo.scene3d.gl.ShaderUniformContract
import com.yujian.ai.backgrounddemo.scene3d.gl.V2FirstFrameState
import com.yujian.ai.backgrounddemo.scene3d.gl.V2LifecycleEvent
import com.yujian.ai.backgrounddemo.scene3d.gl.V2ReadyEvent
import com.yujian.ai.backgrounddemo.scene3d.gl.WaterScene3DRenderer
import com.yujian.ai.backgrounddemo.telemetry.EvidenceExportResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SavedLabCaptureState(
    val activeTab: WaterTabId,
    val tab03Version: Tab03Version,
    val parametersByTab: Map<WaterTabId, WaterRenderParameters>,
    val seedMode: SeedMode,
    val compareOriginalMaster: Boolean,
    val v2DebugMode: Water3DDebugMode,
    val v2DriftEnabled: Boolean,
    val v2SceneParams: WaterSceneParams,
    val staticBackgroundMode: StaticBackgroundMode,
    val tab04SceneParams: Tab04SceneParams = Tab04SceneParams(),
    val tab04ImmersiveMode: Boolean = false,
)

data class WaterLabUiState(
    val activeTab: WaterTabId = WaterTabId.TAB04,
    val parametersByTab: Map<WaterTabId, WaterRenderParameters> = mapOf(
        WaterTabId.TAB01 to WaterRenderParameters.defaultsFor(WaterTabId.TAB01),
        WaterTabId.TAB02 to WaterRenderParameters.defaultsFor(WaterTabId.TAB02),
        WaterTabId.TAB03 to WaterRenderParameters.defaultsFor(WaterTabId.TAB03),
        WaterTabId.TAB04 to WaterRenderParameters.defaultsFor(WaterTabId.TAB04),
    ),
    val seedMode: SeedMode = SeedMode.DETERMINISTIC,
    val compareOriginalMaster: Boolean = false,
    val controlsExpanded: Boolean = true,
    val showDiagnosticsPanel: Boolean = false,
    val showTelemetryChip: Boolean = true,
    val resetEpoch: Int = 0,
    val telemetry: PerformanceSnapshot = PerformanceSnapshot(),
    val lastExportResult: EvidenceExportResult? = null,
    val exportMessage: String? = null,
    val evidenceCaptureInProgress: Boolean = false,
    /**
     * Round07 §2.2: Tab3 is frozen on its original V1 AGSL/Canvas pipeline (`AGSL_TAB03_FULL`).
     * Tab3 NEVER mounts WaterBackground3DHost and NEVER manages Tab4 GLES3 state.
     */
    val tab03Version: Tab03Version = Tab03Version.V1,
    /** Round07 P0-00: Dedicated standalone Tab4 (`04 水下世界`) GLES3 state. */
    val tab04State: Tab04RenderState = Tab04RenderState(),
    // Evidence/diagnostics mirrors kept in sync with Tab4 GLES3 host only (never read by Tab3).
    val v2DebugMode: Water3DDebugMode = Water3DDebugMode.NEUTRAL,
    val v2DriftEnabled: Boolean = true,
    val v2Ready: Boolean = false,
    val v2CpuSubmitMs: Float = 0f,
    val v2FirstFrameDrawn: Boolean = false,
    val v2SceneParams: WaterSceneParams = Tab04SceneParams().toWaterSceneParams(),
    val selectedRenderer: EffectiveRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
    val actualRenderer: EffectiveRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
    val fallbackReason: String? = null,
    val actualQualityLevel: String = "Q0",
    val v2SeedEpoch: Int = 0,
    val v2HostInstanceId: Long = -1L,
    val v2ContextGeneration: Int = -1,
    val v2SurfaceGeneration: Int = 0,
    val v2LifecycleStage: String = "NONE",
    val v2FirstFrameState: V2FirstFrameState = V2FirstFrameState.NONE,
    val retiredV2HostIds: Set<Long> = emptySet(),
    val v2SurfaceWidth: Int = 0,
    val v2SurfaceHeight: Int = 0,
    val v2StallReason: String? = null,
    val v2InitFailure: ShaderUniformContract.InitFailureRecord? = null,
    val v2LastDiagnostic: WaterScene3DRenderer.DiagnosticSnapshot? = null,
    val v2OutputVerified: Boolean = false,
    val v2RetryToken: Int = 0,
    val staticBackgroundMode: StaticBackgroundMode = StaticBackgroundMode.AUTO,
    val immersiveMode: Boolean = false,
) {
    val activeParameters: WaterRenderParameters
        get() = parametersByTab[activeTab] ?: WaterRenderParameters.defaultsFor(activeTab)

    /** Round07 §2.2 & P0-00: Tab4 has no static-master compare; Tab1–3 preserve original compare. */
    val compareMasterAllowed: Boolean
        get() = activeTab != WaterTabId.TAB04

    /**
     * Round07 P0-00 independent mounting contract:
     * - TAB01 / TAB02 / TAB03 -> V1 host ONLY (`v1HostAllowed = true`, `tab04HostAllowed = false`).
     * - TAB04 -> Standalone GLES3 host ONLY (`v1HostAllowed = false`, NEVER uses V1 static cover/fallback).
     */
    val v1HostAllowed: Boolean
        get() = activeTab != WaterTabId.TAB04

    val tab04HostAllowed: Boolean
        get() = activeTab == WaterTabId.TAB04 && !tab04State.isFailed

    /** Honest static-background participation label for UI and Evidence export. */
    val staticBackgroundParticipation: StaticBackgroundParticipation
        get() = when {
            activeTab == WaterTabId.TAB04 ->
                if (staticBackgroundMode == StaticBackgroundMode.STATIC_BACKGROUND_DISABLED) {
                    StaticBackgroundParticipation.DISABLED_DIAGNOSTIC
                } else {
                    StaticBackgroundParticipation.NONE_V2_EXCLUSIVE
                }
            compareOriginalMaster -> StaticBackgroundParticipation.MASTER_COMPARE
            else -> StaticBackgroundParticipation.V1_PRIMARY_TAB
        }
}

class YujianBackgroundLabViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(WaterLabUiState())
    val uiState: StateFlow<WaterLabUiState> = _uiState.asStateFlow()

    private fun WaterLabUiState.withRetiredTab04Host(
        targetLifecycle: Tab04LifecycleState = Tab04LifecycleState.TAB04_GLES3_RELEASED,
    ): WaterLabUiState {
        val currentHostId = tab04State.identity.hostInstanceId
        val nextRetiredTab04 = if (currentHostId != -1L) {
            tab04State.identity.retiredHostIds + currentHostId
        } else {
            tab04State.identity.retiredHostIds
        }
        val nextRetiredLegacy = if (v2HostInstanceId != -1L) {
            retiredV2HostIds + v2HostInstanceId
        } else {
            retiredV2HostIds
        }
        val mergedRetired = nextRetiredTab04 + nextRetiredLegacy
        return copy(
            tab04State = tab04State.copy(
                lifecycleState = targetLifecycle,
                identity = tab04State.identity.copy(
                    hostInstanceId = -1L,
                    contextGeneration = -1,
                    surfaceGeneration = 0,
                    rendererPath = targetLifecycle.code,
                    retiredHostIds = mergedRetired,
                ),
                outputVerified = false,
                firstFrameSubmitted = false,
                immersiveMode = false,
                failureReason = null,
            ),
            retiredV2HostIds = mergedRetired,
            v2HostInstanceId = -1L,
            v2ContextGeneration = -1,
            v2SurfaceGeneration = 0,
            v2Ready = false,
            v2OutputVerified = false,
            v2FirstFrameDrawn = false,
            v2LifecycleStage = if (targetLifecycle == Tab04LifecycleState.TAB04_GLES3_RELEASED) "RELEASED" else "NONE",
            v2FirstFrameState = if (targetLifecycle == Tab04LifecycleState.TAB04_GLES3_RELEASED) {
                V2FirstFrameState.RELEASED
            } else {
                V2FirstFrameState.NONE
            },
            v2StallReason = null,
            immersiveMode = false,
        )
    }

    /** Round07 P0-08: Immersive fullscreen mode is strictly scoped to Tab4 (`04 水下世界`). */
    fun setTab04ImmersiveMode(immersive: Boolean) {
        _uiState.update { state ->
            val effective = immersive && state.activeTab == WaterTabId.TAB04
            state.copy(
                immersiveMode = effective,
                tab04State = state.tab04State.copy(immersiveMode = effective),
            )
        }
    }

    fun setImmersiveMode(immersive: Boolean) = setTab04ImmersiveMode(immersive)

    fun selectTab(tab: WaterTabId) {
        _uiState.update { state ->
            if (state.activeTab == tab) return@update state
            val leavingTab04 = state.activeTab == WaterTabId.TAB04
            val enteringTab04 = tab == WaterTabId.TAB04
            val base = when {
                leavingTab04 -> state.withRetiredTab04Host(Tab04LifecycleState.TAB04_GLES3_RELEASED)
                enteringTab04 -> state.withRetiredTab04Host(Tab04LifecycleState.TAB04_GLES3_INITIALIZING)
                else -> state
            }
            val selected = when (tab) {
                WaterTabId.TAB01 -> EffectiveRenderer.TAB01_V1_CANVAS
                WaterTabId.TAB02 -> EffectiveRenderer.TAB02_V1_AGSL
                WaterTabId.TAB03 -> EffectiveRenderer.TAB03_V1_AGSL
                WaterTabId.TAB04 -> EffectiveRenderer.TAB04_GLES3_INITIALIZING
            }
            val nextCompare = if (enteringTab04) false else base.compareOriginalMaster
            val actual = when {
                enteringTab04 -> EffectiveRenderer.TAB04_GLES3_INITIALIZING
                nextCompare -> EffectiveRenderer.MASTER_STATIC
                else -> selected
            }
            base.copy(
                activeTab = tab,
                tab03Version = Tab03Version.V1,
                compareOriginalMaster = nextCompare,
                selectedRenderer = selected,
                actualRenderer = actual,
                fallbackReason = null,
                v2InitFailure = if (enteringTab04) null else base.v2InitFailure,
                v2LastDiagnostic = if (enteringTab04) null else base.v2LastDiagnostic,
                tab04State = if (enteringTab04) {
                    base.tab04State.copy(
                        lifecycleState = Tab04LifecycleState.TAB04_GLES3_INITIALIZING,
                        identity = base.tab04State.identity.copy(
                            rendererPath = Tab04LifecycleState.TAB04_GLES3_INITIALIZING.code,
                        ),
                        failureReason = null,
                        initFailure = null,
                        lastDiagnostic = null,
                        immersiveMode = false,
                    )
                } else {
                    base.tab04State.copy(immersiveMode = false)
                },
                immersiveMode = false,
            )
        }
    }

    fun updateActiveParameters(transform: (WaterRenderParameters) -> WaterRenderParameters) {
        _uiState.update { state ->
            val current = state.activeParameters
            val updated = transform(current).bounded()
            val nextTab04 = if (state.activeTab == WaterTabId.TAB04) {
                val nextScene = state.tab04State.sceneParams.copy(
                    motionEnabled = updated.motionEnabled,
                    bubblesEnabled = updated.bubblesEnabled,
                    bubbleDensity = updated.bubbleDensity,
                    bubbleSpeed = updated.bubbleSpeed,
                    sunlightEnabled = updated.sunlightEnabled,
                    causticsEnabled = updated.causticsEnabled,
                    refractionEnabled = updated.refractionEnabled,
                ).bounded()
                state.tab04State.copy(sceneParams = nextScene)
            } else {
                state.tab04State
            }
            state.copy(
                parametersByTab = state.parametersByTab + (state.activeTab to updated),
                tab04State = nextTab04,
                v2SceneParams = if (state.activeTab == WaterTabId.TAB04) {
                    nextTab04.sceneParams.toWaterSceneParams()
                } else {
                    state.v2SceneParams
                },
            )
        }
    }

    fun togglePlayPause() {
        updateActiveParameters { it.copy(motionEnabled = !it.motionEnabled) }
    }

    fun resetTab04() {
        _uiState.update { state ->
            val defaults = WaterRenderParameters.defaultsFor(WaterTabId.TAB04)
            val defaultTab04Params = Tab04SceneParams()
            val base = state.withRetiredTab04Host(Tab04LifecycleState.TAB04_GLES3_INITIALIZING)
            base.copy(
                parametersByTab = state.parametersByTab + (WaterTabId.TAB04 to defaults),
                resetEpoch = state.resetEpoch + 1,
                tab04State = base.tab04State.copy(
                    lifecycleState = Tab04LifecycleState.TAB04_GLES3_INITIALIZING,
                    sceneParams = defaultTab04Params,
                    quality = Tab04QualityState(),
                    performance = Tab04PerformanceSnapshot(),
                    failureReason = null,
                    initFailure = null,
                    lastDiagnostic = null,
                    immersiveMode = false,
                ),
                v2SceneParams = defaultTab04Params.toWaterSceneParams(),
                v2DebugMode = Water3DDebugMode.NEUTRAL,
                v2DriftEnabled = true,
                v2InitFailure = null,
                v2LastDiagnostic = null,
                actualQualityLevel = "Q0",
                selectedRenderer = if (state.activeTab == WaterTabId.TAB04) {
                    EffectiveRenderer.TAB04_GLES3_INITIALIZING
                } else {
                    state.selectedRenderer
                },
                actualRenderer = if (state.activeTab == WaterTabId.TAB04) {
                    EffectiveRenderer.TAB04_GLES3_INITIALIZING
                } else {
                    state.actualRenderer
                },
                fallbackReason = null,
                staticBackgroundMode = StaticBackgroundMode.AUTO,
                immersiveMode = false,
            )
        }
    }

    fun resetActiveTab() {
        if (_uiState.value.activeTab == WaterTabId.TAB04) {
            resetTab04()
            return
        }
        _uiState.update { state ->
            val defaults = WaterRenderParameters.defaultsFor(state.activeTab)
            val selected = when (state.activeTab) {
                WaterTabId.TAB01 -> EffectiveRenderer.TAB01_V1_CANVAS
                WaterTabId.TAB02 -> EffectiveRenderer.TAB02_V1_AGSL
                WaterTabId.TAB03 -> EffectiveRenderer.TAB03_V1_AGSL
                WaterTabId.TAB04 -> EffectiveRenderer.TAB04_GLES3_INITIALIZING
            }
            state.copy(
                parametersByTab = state.parametersByTab + (state.activeTab to defaults),
                compareOriginalMaster = false,
                resetEpoch = state.resetEpoch + 1,
                selectedRenderer = selected,
                actualRenderer = selected,
                staticBackgroundMode = StaticBackgroundMode.AUTO,
                fallbackReason = null,
            )
        }
    }

    fun toggleSeedMode() {
        _uiState.update { state ->
            val next = if (state.seedMode == SeedMode.DETERMINISTIC) SeedMode.NORMAL else SeedMode.DETERMINISTIC
            val nextEpoch = state.v2SeedEpoch + 1
            state.copy(
                seedMode = next,
                resetEpoch = state.resetEpoch + 1,
                v2SeedEpoch = nextEpoch,
                tab04State = state.tab04State.copy(
                    sceneParams = state.tab04State.sceneParams.copy(seedEpoch = nextEpoch),
                ),
            )
        }
    }

    fun toggleCompareOriginalMaster() {
        _uiState.update { state ->
            if (!state.compareMasterAllowed) {
                return@update if (state.compareOriginalMaster) state.copy(compareOriginalMaster = false) else state
            }
            val nextCompare = !state.compareOriginalMaster
            val baseRenderer = when (state.activeTab) {
                WaterTabId.TAB01 -> EffectiveRenderer.TAB01_V1_CANVAS
                WaterTabId.TAB02 -> EffectiveRenderer.TAB02_V1_AGSL
                WaterTabId.TAB03 -> EffectiveRenderer.TAB03_V1_AGSL
                WaterTabId.TAB04 -> EffectiveRenderer.TAB04_GLES3_INITIALIZING
            }
            state.copy(
                compareOriginalMaster = nextCompare,
                selectedRenderer = baseRenderer,
                actualRenderer = if (nextCompare) EffectiveRenderer.MASTER_STATIC else baseRenderer,
            )
        }
    }

    fun toggleControlsExpanded() {
        _uiState.update { it.copy(controlsExpanded = !it.controlsExpanded) }
    }

    fun setShowDiagnosticsPanel(show: Boolean) {
        _uiState.update { it.copy(showDiagnosticsPanel = show) }
    }

    fun toggleTelemetryChip() {
        _uiState.update { it.copy(showTelemetryChip = !it.showTelemetryChip) }
    }

    fun onTelemetryUpdated(snapshot: PerformanceSnapshot) {
        _uiState.update { it.copy(telemetry = snapshot) }
    }

    fun setEvidenceCaptureInProgress(inProgress: Boolean, statusMessage: String? = null) {
        _uiState.update {
            it.copy(
                evidenceCaptureInProgress = inProgress,
                exportMessage = statusMessage ?: it.exportMessage,
            )
        }
    }

    fun onEvidenceExported(result: EvidenceExportResult?, message: String) {
        _uiState.update {
            it.copy(
                lastExportResult = result,
                exportMessage = message,
                evidenceCaptureInProgress = false,
            )
        }
    }

    fun dismissExportMessage() {
        _uiState.update { it.copy(exportMessage = null) }
    }

    /**
     * Round07 §2.2: Tab3 is permanently frozen to original AGSL/Canvas (`Tab03Version.V1`).
     * Attempting to switch Tab3 to V2 is ignored so Tab3 never mounts GLES3.
     */
    @Suppress("UNUSED_PARAMETER")
    fun setTab03Version(version: Tab03Version) {
        _uiState.update { state ->
            if (state.activeTab == WaterTabId.TAB03) {
                state.copy(
                    tab03Version = Tab03Version.V1,
                    selectedRenderer = EffectiveRenderer.TAB03_V1_AGSL,
                    actualRenderer = if (state.compareOriginalMaster) {
                        EffectiveRenderer.MASTER_STATIC
                    } else {
                        EffectiveRenderer.TAB03_V1_AGSL
                    },
                )
            } else {
                state.copy(tab03Version = Tab03Version.V1)
            }
        }
    }

    fun setTab04DebugMode(mode: Water3DDebugMode) {
        _uiState.update { state ->
            state.copy(
                v2DebugMode = mode,
                tab04State = state.tab04State.copy(
                    sceneParams = state.tab04State.sceneParams.copy(debugMode = mode),
                ),
            )
        }
    }

    fun setV2DebugMode(mode: Water3DDebugMode) = setTab04DebugMode(mode)

    fun setStaticBackgroundMode(mode: StaticBackgroundMode) {
        _uiState.update { state ->
            state.copy(
                staticBackgroundMode = mode,
                compareOriginalMaster = if (state.activeTab == WaterTabId.TAB04) false else state.compareOriginalMaster,
            )
        }
    }

    fun setTab04DriftEnabled(enabled: Boolean) {
        _uiState.update { state ->
            val nextScene = state.tab04State.sceneParams.copy(driftEnabled = enabled)
            state.copy(
                v2DriftEnabled = enabled,
                tab04State = state.tab04State.copy(sceneParams = nextScene),
                v2SceneParams = nextScene.toWaterSceneParams(),
            )
        }
    }

    fun setV2DriftEnabled(enabled: Boolean) = setTab04DriftEnabled(enabled)

    fun updateTab04SceneParams(transform: (Tab04SceneParams) -> Tab04SceneParams) {
        _uiState.update { state ->
            val nextScene = transform(state.tab04State.sceneParams).bounded()
            val tab04RenderParams = (state.parametersByTab[WaterTabId.TAB04]
                ?: WaterRenderParameters.defaultsFor(WaterTabId.TAB04)).copy(
                motionEnabled = nextScene.motionEnabled,
                bubblesEnabled = nextScene.bubblesEnabled,
                bubbleDensity = nextScene.bubbleDensity,
                bubbleSpeed = nextScene.bubbleSpeed,
                sunlightEnabled = nextScene.sunlightEnabled,
                causticsEnabled = nextScene.causticsEnabled,
                refractionEnabled = nextScene.refractionEnabled,
            ).bounded()
            state.copy(
                tab04State = state.tab04State.copy(sceneParams = nextScene),
                parametersByTab = state.parametersByTab + (WaterTabId.TAB04 to tab04RenderParams),
                v2SceneParams = nextScene.toWaterSceneParams(),
                v2DebugMode = nextScene.debugMode,
                v2DriftEnabled = nextScene.driftEnabled,
            )
        }
    }

    fun updateV2SceneParams(transform: (WaterSceneParams) -> WaterSceneParams) {
        _uiState.update { state ->
            val updated = transform(state.tab04State.sceneParams.toWaterSceneParams())
            val nextScene = state.tab04State.sceneParams.copy(
                fovDegrees = updated.fovDegrees,
                driftEnabled = updated.driftEnabled,
                detailNormal = updated.detailNormal,
                fresnel = updated.fresnel,
                refraction = updated.refraction,
                specular = updated.specular,
                causticsStrength = updated.causticsStrength,
                causticsFrequency = updated.causticsFrequency,
                clarity = updated.clarity,
                lightIntensity = updated.lightIntensity,
                volumetricEnabled = updated.volumetricEnabled,
                volumetricStrength = updated.volumetricStrength,
                volumetricSteps = updated.volumetricSteps,
                volumetricScale = updated.volumetricScale,
                bubbleDensity = updated.bubbleDensity,
                bubbleSpeed = updated.bubbleSpeed,
                bubblesEnabled = updated.bubblesEnabled,
            ).bounded()
            state.copy(
                tab04State = state.tab04State.copy(sceneParams = nextScene),
                v2SceneParams = nextScene.toWaterSceneParams(),
                v2DriftEnabled = nextScene.driftEnabled,
            )
        }
    }

    fun resetV2SceneParams() = resetTab04()

    // ---- Capture state save/apply/restore ----

    fun snapshotUserStateForCapture(): SavedLabCaptureState = _uiState.value.let { s ->
        SavedLabCaptureState(
            activeTab = s.activeTab,
            tab03Version = Tab03Version.V1,
            parametersByTab = s.parametersByTab,
            seedMode = s.seedMode,
            compareOriginalMaster = s.compareOriginalMaster,
            v2DebugMode = s.tab04State.sceneParams.debugMode,
            v2DriftEnabled = s.tab04State.sceneParams.driftEnabled,
            v2SceneParams = s.tab04State.sceneParams.toWaterSceneParams(),
            staticBackgroundMode = s.staticBackgroundMode,
            tab04SceneParams = s.tab04State.sceneParams,
            tab04ImmersiveMode = s.tab04State.immersiveMode,
        )
    }

    fun applyV1CaptureMode(shotName: String) {
        _uiState.update { state ->
            val cleared = if (state.activeTab == WaterTabId.TAB04) {
                state.withRetiredTab04Host(Tab04LifecycleState.TAB04_GLES3_RELEASED)
            } else {
                state
            }
            when (shotName) {
                "01_ORIGINAL_MASTER" -> cleared.copy(
                    activeTab = WaterTabId.TAB01,
                    staticBackgroundMode = StaticBackgroundMode.AUTO,
                    compareOriginalMaster = true,
                    selectedRenderer = EffectiveRenderer.MASTER_STATIC,
                    actualRenderer = EffectiveRenderer.MASTER_STATIC,
                )
                "02_TAB01_V1" -> cleared.copy(
                    activeTab = WaterTabId.TAB01,
                    compareOriginalMaster = false,
                    selectedRenderer = EffectiveRenderer.TAB01_V1_CANVAS,
                    actualRenderer = EffectiveRenderer.TAB01_V1_CANVAS,
                )
                "03_TAB02_V1" -> cleared.copy(
                    activeTab = WaterTabId.TAB02,
                    compareOriginalMaster = false,
                    selectedRenderer = EffectiveRenderer.TAB02_V1_AGSL,
                    actualRenderer = EffectiveRenderer.TAB02_V1_AGSL,
                )
                "04_TAB03_V1" -> cleared.copy(
                    activeTab = WaterTabId.TAB03,
                    tab03Version = Tab03Version.V1,
                    compareOriginalMaster = false,
                    selectedRenderer = EffectiveRenderer.TAB03_V1_AGSL,
                    actualRenderer = EffectiveRenderer.TAB03_V1_AGSL,
                )
                else -> cleared
            }
        }
    }

    fun switchToTab04ForCapture(preserveDiagnosticMode: StaticBackgroundMode) {
        _uiState.update { state ->
            if (state.activeTab == WaterTabId.TAB04 && !state.compareOriginalMaster) {
                return@update state.copy(staticBackgroundMode = preserveDiagnosticMode)
            }
            state.withRetiredTab04Host(Tab04LifecycleState.TAB04_GLES3_INITIALIZING).copy(
                activeTab = WaterTabId.TAB04,
                tab03Version = Tab03Version.V1,
                compareOriginalMaster = false,
                staticBackgroundMode = preserveDiagnosticMode,
                selectedRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
                actualRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
                fallbackReason = null,
            )
        }
    }

    fun switchToTab03V2ForCapture(preserveDiagnosticMode: StaticBackgroundMode) =
        switchToTab04ForCapture(preserveDiagnosticMode)

    fun restoreUserStateAfterCapture(saved: SavedLabCaptureState) {
        _uiState.update { state ->
            val sameTab = state.activeTab == saved.activeTab &&
                state.compareOriginalMaster == saved.compareOriginalMaster
            val base = if (sameTab) {
                state
            } else {
                state.withRetiredTab04Host(
                    if (saved.activeTab == WaterTabId.TAB04) {
                        Tab04LifecycleState.TAB04_GLES3_INITIALIZING
                    } else {
                        Tab04LifecycleState.TAB04_GLES3_RELEASED
                    },
                )
            }
            val selected = when (saved.activeTab) {
                WaterTabId.TAB01 -> EffectiveRenderer.TAB01_V1_CANVAS
                WaterTabId.TAB02 -> EffectiveRenderer.TAB02_V1_AGSL
                WaterTabId.TAB03 -> EffectiveRenderer.TAB03_V1_AGSL
                WaterTabId.TAB04 -> EffectiveRenderer.TAB04_GLES3_INITIALIZING
            }
            val actual = when {
                sameTab && saved.activeTab == WaterTabId.TAB04 -> state.actualRenderer
                saved.compareOriginalMaster && saved.activeTab != WaterTabId.TAB04 -> EffectiveRenderer.MASTER_STATIC
                else -> selected
            }
            val restoredImmersive = saved.tab04ImmersiveMode && saved.activeTab == WaterTabId.TAB04
            base.copy(
                activeTab = saved.activeTab,
                tab03Version = Tab03Version.V1,
                parametersByTab = saved.parametersByTab,
                seedMode = saved.seedMode,
                compareOriginalMaster = if (saved.activeTab == WaterTabId.TAB04) false else saved.compareOriginalMaster,
                tab04State = base.tab04State.copy(
                    sceneParams = saved.tab04SceneParams,
                    immersiveMode = restoredImmersive,
                ),
                v2DebugMode = saved.tab04SceneParams.debugMode,
                v2DriftEnabled = saved.tab04SceneParams.driftEnabled,
                v2SceneParams = saved.tab04SceneParams.toWaterSceneParams(),
                staticBackgroundMode = saved.staticBackgroundMode,
                selectedRenderer = selected,
                actualRenderer = actual,
                immersiveMode = restoredImmersive,
            )
        }
    }

    /**
     * Round07 P0-00: Independent Tab4 GLES3 7-state lifecycle machine.
     * - Rejects retired/destroyed host callbacks
     * - Rejects foreign host IDs
     * - Rejects stale EGL context generations & stale surface generations
     * - NEVER enters TAB04_GLES3_ACTIVE until real PixelCopy OUTPUT_VERIFIED succeeds
     * - Ignores events when Tab4 is not active (unless RELEASED cleanup)
     */
    fun onTab04LifecycleEvent(event: V2ReadyEvent) {
        _uiState.update { state ->
            val t4 = state.tab04State
            val id = t4.identity
            if (event.hostInstanceId in id.retiredHostIds || event.hostInstanceId in state.retiredV2HostIds) {
                return@update state
            }
            if (id.hostInstanceId != -1L && event.hostInstanceId != id.hostInstanceId) {
                return@update state
            }
            if (id.hostInstanceId == event.hostInstanceId &&
                id.contextGeneration > event.contextGeneration
            ) {
                return@update state
            }
            if (id.hostInstanceId == event.hostInstanceId &&
                id.contextGeneration == event.contextGeneration &&
                event.surfaceGeneration < id.surfaceGeneration &&
                event.event != V2LifecycleEvent.RELEASED
            ) {
                return@update state
            }
            if (state.activeTab != WaterTabId.TAB04 && event.event != V2LifecycleEvent.RELEASED) {
                return@update state
            }

            when (event.event) {
                V2LifecycleEvent.INITIALIZING -> {
                    val nextId = id.copy(
                        hostInstanceId = event.hostInstanceId,
                        contextGeneration = event.contextGeneration,
                        surfaceGeneration = event.surfaceGeneration,
                        rendererPath = Tab04LifecycleState.TAB04_GLES3_INITIALIZING.code,
                    )
                    state.copy(
                        tab04State = t4.copy(
                            lifecycleState = Tab04LifecycleState.TAB04_GLES3_INITIALIZING,
                            identity = nextId,
                            outputVerified = false,
                            firstFrameSubmitted = false,
                            failureReason = null,
                            initFailure = null,
                            lastDiagnostic = null,
                        ),
                        v2HostInstanceId = nextId.hostInstanceId,
                        v2ContextGeneration = nextId.contextGeneration,
                        v2SurfaceGeneration = nextId.surfaceGeneration,
                        v2LifecycleStage = Tab04LifecycleState.TAB04_GLES3_INITIALIZING.code,
                        v2FirstFrameState = V2FirstFrameState.RESOURCES_INITIALIZING,
                        v2OutputVerified = false,
                        v2Ready = false,
                        v2FirstFrameDrawn = false,
                        v2StallReason = null,
                        v2InitFailure = null,
                        v2LastDiagnostic = null,
                        actualRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
                    )
                }
                V2LifecycleEvent.RESOURCES_READY -> {
                    val nextId = id.copy(
                        hostInstanceId = event.hostInstanceId,
                        contextGeneration = event.contextGeneration,
                        surfaceGeneration = event.surfaceGeneration,
                        rendererPath = Tab04LifecycleState.TAB04_GLES3_RESOURCES_READY.code,
                    )
                    state.copy(
                        tab04State = t4.copy(
                            lifecycleState = Tab04LifecycleState.TAB04_GLES3_RESOURCES_READY,
                            identity = nextId,
                            outputVerified = false,
                            firstFrameSubmitted = false,
                            failureReason = null,
                            initFailure = null,
                        ),
                        v2HostInstanceId = nextId.hostInstanceId,
                        v2ContextGeneration = nextId.contextGeneration,
                        v2SurfaceGeneration = nextId.surfaceGeneration,
                        v2LifecycleStage = Tab04LifecycleState.TAB04_GLES3_RESOURCES_READY.code,
                        v2FirstFrameState = V2FirstFrameState.RESOURCES_READY,
                        v2OutputVerified = false,
                        v2Ready = false,
                        v2FirstFrameDrawn = false,
                        v2StallReason = null,
                        v2InitFailure = null,
                        actualRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
                    )
                }
                V2LifecycleEvent.FIRST_FRAME_SUBMITTED -> {
                    val verifying = event.firstFrameState == V2FirstFrameState.SURFACE_OUTPUT_VERIFYING
                    val nextLifecycle = if (verifying) {
                        Tab04LifecycleState.TAB04_GLES3_OUTPUT_VERIFYING
                    } else {
                        Tab04LifecycleState.TAB04_GLES3_FIRST_FRAME_SUBMITTED
                    }
                    val stageState = if (verifying) {
                        V2FirstFrameState.SURFACE_OUTPUT_VERIFYING
                    } else {
                        V2FirstFrameState.FIRST_FRAME_SUBMITTED
                    }
                    val nextSurfGen = maxOf(id.surfaceGeneration, event.surfaceGeneration)
                    val nextId = id.copy(
                        hostInstanceId = event.hostInstanceId,
                        contextGeneration = event.contextGeneration,
                        surfaceGeneration = nextSurfGen,
                        rendererPath = nextLifecycle.code,
                    )
                    state.copy(
                        tab04State = t4.copy(
                            lifecycleState = nextLifecycle,
                            identity = nextId,
                            firstFrameSubmitted = true,
                            // CRITICAL: submit/verifying NEVER promotes to TAB04_GLES3_ACTIVE.
                            outputVerified = false,
                        ),
                        v2HostInstanceId = nextId.hostInstanceId,
                        v2ContextGeneration = nextId.contextGeneration,
                        v2SurfaceGeneration = nextSurfGen,
                        v2LifecycleStage = nextLifecycle.code,
                        v2FirstFrameState = stageState,
                        v2FirstFrameDrawn = true,
                        v2OutputVerified = false,
                        v2Ready = false,
                        actualRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
                    )
                }
                V2LifecycleEvent.OUTPUT_VERIFIED -> {
                    val nextSurfGen = maxOf(id.surfaceGeneration, event.surfaceGeneration)
                    val nextId = id.copy(
                        hostInstanceId = event.hostInstanceId,
                        contextGeneration = event.contextGeneration,
                        surfaceGeneration = nextSurfGen,
                        surfaceWidth = event.diagnostic?.surfaceWidth ?: id.surfaceWidth,
                        surfaceHeight = event.diagnostic?.surfaceHeight ?: id.surfaceHeight,
                        rendererPath = Tab04LifecycleState.TAB04_GLES3_ACTIVE.code,
                    )
                    val diag = event.diagnostic ?: t4.lastDiagnostic
                    state.copy(
                        tab04State = t4.copy(
                            lifecycleState = Tab04LifecycleState.TAB04_GLES3_ACTIVE,
                            identity = nextId,
                            firstFrameSubmitted = true,
                            outputVerified = true,
                            failureReason = null,
                            initFailure = null,
                            lastDiagnostic = diag,
                        ),
                        v2HostInstanceId = nextId.hostInstanceId,
                        v2ContextGeneration = nextId.contextGeneration,
                        v2SurfaceGeneration = nextSurfGen,
                        v2SurfaceWidth = nextId.surfaceWidth,
                        v2SurfaceHeight = nextId.surfaceHeight,
                        v2LifecycleStage = Tab04LifecycleState.TAB04_GLES3_ACTIVE.code,
                        v2FirstFrameState = V2FirstFrameState.SURFACE_OUTPUT_VERIFIED,
                        v2Ready = true,
                        v2OutputVerified = true,
                        v2FirstFrameDrawn = true,
                        v2StallReason = null,
                        v2InitFailure = null,
                        v2LastDiagnostic = diag,
                        actualRenderer = EffectiveRenderer.TAB04_GLES3_ACTIVE,
                        fallbackReason = null,
                    )
                }
                V2LifecycleEvent.FAILED -> {
                    val frozen = event.initFailure ?: t4.initFailure ?: state.v2InitFailure
                    val fullReason = event.reason.ifEmpty {
                        frozen?.failureReason ?: "Tab4 GLES3 水下世界初始化失败"
                    }
                    val nextSurfGen = maxOf(id.surfaceGeneration, event.surfaceGeneration)
                    val nextId = id.copy(
                        hostInstanceId = event.hostInstanceId,
                        contextGeneration = event.contextGeneration,
                        surfaceGeneration = nextSurfGen,
                        rendererPath = Tab04LifecycleState.TAB04_GLES3_FAILED.code,
                    )
                    val diag = event.diagnostic ?: t4.lastDiagnostic
                    state.copy(
                        tab04State = t4.copy(
                            lifecycleState = Tab04LifecycleState.TAB04_GLES3_FAILED,
                            identity = nextId,
                            outputVerified = false,
                            failureReason = fullReason,
                            initFailure = frozen,
                            lastDiagnostic = diag,
                            immersiveMode = false,
                        ),
                        v2HostInstanceId = nextId.hostInstanceId,
                        v2ContextGeneration = nextId.contextGeneration,
                        v2SurfaceGeneration = nextSurfGen,
                        v2LifecycleStage = Tab04LifecycleState.TAB04_GLES3_FAILED.code,
                        v2FirstFrameState = V2FirstFrameState.FAILED,
                        v2Ready = false,
                        v2OutputVerified = false,
                        actualRenderer = EffectiveRenderer.TAB04_GLES3_FAILED,
                        fallbackReason = fullReason,
                        v2StallReason = fullReason,
                        v2InitFailure = frozen,
                        v2LastDiagnostic = diag,
                        immersiveMode = false,
                    )
                }
                V2LifecycleEvent.RELEASED -> {
                    val wasFailed = t4.lifecycleState == Tab04LifecycleState.TAB04_GLES3_FAILED
                    val nextRetired = if (event.hostInstanceId > 0L) {
                        id.retiredHostIds + event.hostInstanceId
                    } else {
                        id.retiredHostIds
                    }
                    val nextLifecycle = if (wasFailed) {
                        Tab04LifecycleState.TAB04_GLES3_FAILED
                    } else {
                        Tab04LifecycleState.TAB04_GLES3_RELEASED
                    }
                    state.copy(
                        tab04State = t4.copy(
                            lifecycleState = nextLifecycle,
                            identity = id.copy(
                                hostInstanceId = -1L,
                                contextGeneration = -1,
                                surfaceGeneration = 0,
                                rendererPath = nextLifecycle.code,
                                retiredHostIds = nextRetired,
                            ),
                            outputVerified = false,
                            firstFrameSubmitted = false,
                        ),
                        retiredV2HostIds = nextRetired,
                        v2HostInstanceId = -1L,
                        v2ContextGeneration = -1,
                        v2SurfaceGeneration = 0,
                        v2LifecycleStage = nextLifecycle.code,
                        v2FirstFrameState = if (wasFailed) V2FirstFrameState.FAILED else V2FirstFrameState.RELEASED,
                        v2Ready = false,
                        v2OutputVerified = false,
                        v2FirstFrameDrawn = false,
                    )
                }
            }
        }
    }

    fun onV2LifecycleEvent(event: V2ReadyEvent) = onTab04LifecycleEvent(event)

    fun onV2Ready(ready: Boolean, detail: String) {
        _uiState.update { state ->
            if (state.activeTab != WaterTabId.TAB04) return@update state
            val nextLifecycle = if (ready) {
                Tab04LifecycleState.TAB04_GLES3_ACTIVE
            } else {
                Tab04LifecycleState.TAB04_GLES3_FAILED
            }
            val reason = if (ready) null else detail.ifEmpty {
                state.tab04State.initFailure?.failureReason ?: "Tab4 GLES3 初始化失败"
            }
            state.copy(
                tab04State = state.tab04State.copy(
                    lifecycleState = nextLifecycle,
                    identity = state.tab04State.identity.copy(rendererPath = nextLifecycle.code),
                    outputVerified = ready,
                    firstFrameSubmitted = ready || state.tab04State.firstFrameSubmitted,
                    failureReason = reason,
                ),
                v2Ready = ready,
                v2OutputVerified = ready,
                v2FirstFrameState = if (ready) V2FirstFrameState.SURFACE_OUTPUT_VERIFIED else V2FirstFrameState.FAILED,
                v2LifecycleStage = nextLifecycle.code,
                actualRenderer = if (ready) EffectiveRenderer.TAB04_GLES3_ACTIVE else EffectiveRenderer.TAB04_GLES3_FAILED,
                fallbackReason = reason,
                v2StallReason = reason,
            )
        }
    }

    /** Round07 P0-00: Explicit user retry for Tab4 GLES3 host. */
    fun retryTab04() {
        _uiState.update { state ->
            val base = state.withRetiredTab04Host(Tab04LifecycleState.TAB04_GLES3_INITIALIZING)
            val nextToken = base.tab04State.identity.retryToken + 1
            base.copy(
                tab04State = base.tab04State.copy(
                    lifecycleState = Tab04LifecycleState.TAB04_GLES3_INITIALIZING,
                    identity = base.tab04State.identity.copy(
                        retryToken = nextToken,
                        rendererPath = Tab04LifecycleState.TAB04_GLES3_INITIALIZING.code,
                    ),
                    failureReason = null,
                    initFailure = null,
                    lastDiagnostic = null,
                ),
                v2RetryToken = nextToken,
                selectedRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
                actualRenderer = EffectiveRenderer.TAB04_GLES3_INITIALIZING,
                fallbackReason = null,
                v2InitFailure = null,
                v2LastDiagnostic = null,
            )
        }
    }

    fun retryV2() = retryTab04()

    fun onTab04FrameStats(
        cpuSubmitMs: Float,
        firstFrame: Boolean,
        fps: Float = 0f,
        p95Ms: Float = 0f,
        activeBubbles: Int = 0,
        frameId: Long = 0L,
        gpuTimingStatus: String = "GPU_TIMING_UNAVAILABLE",
    ) {
        _uiState.update { state ->
            state.copy(
                v2CpuSubmitMs = cpuSubmitMs,
                v2FirstFrameDrawn = firstFrame,
                tab04State = state.tab04State.copy(
                    firstFrameSubmitted = firstFrame || state.tab04State.firstFrameSubmitted,
                    performance = Tab04PerformanceSnapshot(
                        fps = fps,
                        cpuSubmitMs = cpuSubmitMs,
                        p95FrameTimeMs = p95Ms,
                        activeBubbleCount = activeBubbles,
                        frameId = frameId,
                        gpuTimingStatus = gpuTimingStatus,
                    ),
                ),
            )
        }
    }

    fun onV2FrameStats(cpuSubmitMs: Float, firstFrame: Boolean) =
        onTab04FrameStats(cpuSubmitMs = cpuSubmitMs, firstFrame = firstFrame)

    fun onTab04Quality(level: String) {
        _uiState.update { state ->
            state.copy(
                actualQualityLevel = level,
                tab04State = state.tab04State.copy(
                    quality = state.tab04State.quality.copy(tierLabel = level),
                ),
            )
        }
    }

    fun onV2Quality(level: String) = onTab04Quality(level)
}
