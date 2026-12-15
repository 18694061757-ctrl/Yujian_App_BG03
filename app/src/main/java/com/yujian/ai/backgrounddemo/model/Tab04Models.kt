package com.yujian.ai.backgrounddemo.model

import com.yujian.ai.backgrounddemo.scene3d.WaterSceneParams
import com.yujian.ai.backgrounddemo.scene3d.gl.ShaderUniformContract
import com.yujian.ai.backgrounddemo.scene3d.gl.WaterScene3DRenderer

/**
 * Round07 P0-00: Independent Tab4 GLES3 underwater world lifecycle states.
 * Never shared with Tab3 V1/AGSL state; only real PixelCopy surface output verification
 * promotes the state machine into [TAB04_GLES3_ACTIVE].
 */
enum class Tab04LifecycleState(val code: String, val displayLabel: String) {
    TAB04_GLES3_INITIALIZING("TAB04_GLES3_INITIALIZING", "初始化 GLES3"),
    TAB04_GLES3_RESOURCES_READY("TAB04_GLES3_RESOURCES_READY", "资源就绪"),
    TAB04_GLES3_FIRST_FRAME_SUBMITTED("TAB04_GLES3_FIRST_FRAME_SUBMITTED", "首帧已提交"),
    TAB04_GLES3_OUTPUT_VERIFYING("TAB04_GLES3_OUTPUT_VERIFYING", "输出校验中"),
    TAB04_GLES3_ACTIVE("TAB04_GLES3_ACTIVE", "GLES3 运行中"),
    TAB04_GLES3_FAILED("TAB04_GLES3_FAILED", "GLES3 异常"),
    TAB04_GLES3_RELEASED("TAB04_GLES3_RELEASED", "已释放"),
}

/**
 * Round07 P0-00: Dedicated Tab4 GL host identity. Preserved across immersive mode toggles
 * so entering/exiting fullscreen never destroys the EGL context or resets bubbles/waves.
 */
data class Tab04RendererIdentity(
    val hostInstanceId: Long = -1L,
    val contextGeneration: Int = -1,
    val surfaceGeneration: Int = 0,
    val surfaceWidth: Int = 0,
    val surfaceHeight: Int = 0,
    val rendererPath: String = Tab04LifecycleState.TAB04_GLES3_INITIALIZING.code,
    val retryToken: Int = 0,
    val retiredHostIds: Set<Long> = emptySet(),
)

/**
 * Round07 P0-00: Independent Tab4 3D underwater world parameters.
 * Defaults enable full 3D depth, continuous surface waves, bright volumetric shafts,
 * physical world-space floor caustics, and multi-depth rising bubbles immediately on entry.
 */
data class Tab04SceneParams(
    val fovDegrees: Float = 55f,
    val driftEnabled: Boolean = true,
    val detailNormal: Float = 0.60f,
    val fresnel: Float = 1.0f,
    val refraction: Float = 0.75f,
    val specular: Float = 0.90f,
    val causticsEnabled: Boolean = true,
    val causticsStrength: Float = 0.88f,
    val causticsFrequency: Float = 0.85f,
    val clarity: Float = 1.10f,
    val lightIntensity: Float = 1.10f,
    val sunlightEnabled: Boolean = true,
    val volumetricEnabled: Boolean = true,
    val volumetricStrength: Float = 0.82f,
    val volumetricSteps: Int = 10,
    val volumetricScale: Float = 0.5f,
    val bubblesEnabled: Boolean = true,
    val bubbleDensity: Float = 0.72f,
    val bubbleSpeed: Float = 1.05f,
    val refractionEnabled: Boolean = true,
    val motionEnabled: Boolean = true,
    val debugMode: Water3DDebugMode = Water3DDebugMode.NEUTRAL,
    val seedEpoch: Int = 0,
) {
    fun bounded(): Tab04SceneParams = copy(
        fovDegrees = fovDegrees.coerceIn(35f, 85f),
        detailNormal = detailNormal.coerceIn(0f, 1f),
        fresnel = fresnel.coerceIn(0f, 2f),
        refraction = refraction.coerceIn(0f, 1f),
        specular = specular.coerceIn(0f, 2f),
        causticsStrength = causticsStrength.coerceIn(0f, 2f),
        causticsFrequency = causticsFrequency.coerceIn(0.2f, 3f),
        clarity = clarity.coerceIn(0.2f, 3f),
        lightIntensity = lightIntensity.coerceIn(0f, 4f),
        volumetricStrength = volumetricStrength.coerceIn(0f, 2f),
        volumetricSteps = volumetricSteps.coerceIn(4, 16),
        volumetricScale = volumetricScale.coerceIn(0.25f, 1f),
        bubbleDensity = bubbleDensity.coerceIn(0f, 1f),
        bubbleSpeed = bubbleSpeed.coerceIn(0.25f, 2.2f),
    )

    fun toWaterSceneParams(): WaterSceneParams = WaterSceneParams(
        fovDegrees = fovDegrees,
        driftEnabled = driftEnabled,
        detailNormal = detailNormal,
        fresnel = fresnel,
        refraction = if (refractionEnabled) refraction else 0f,
        specular = specular,
        causticsStrength = if (causticsEnabled) causticsStrength else 0f,
        causticsFrequency = causticsFrequency,
        clarity = clarity,
        lightIntensity = if (sunlightEnabled) lightIntensity else 0f,
        volumetricEnabled = volumetricEnabled && sunlightEnabled,
        volumetricStrength = if (volumetricEnabled && sunlightEnabled) volumetricStrength else 0f,
        volumetricSteps = volumetricSteps,
        volumetricScale = volumetricScale,
        bubbleDensity = bubbleDensity,
        bubbleSpeed = bubbleSpeed,
        bubblesEnabled = bubblesEnabled,
    )
}

/** Round07 P0-00: Tab4 independent performance telemetry snapshot. */
data class Tab04PerformanceSnapshot(
    val fps: Float = 0f,
    val cpuSubmitMs: Float = 0f,
    val p95FrameTimeMs: Float = 0f,
    val activeBubbleCount: Int = 0,
    val frameId: Long = 0L,
    val gpuTimingStatus: String = "GPU_TIMING_UNAVAILABLE",
)

/** Round07 P0-00: Tab4 independent Q0–Q7 quality tier status. */
data class Tab04QualityState(
    val tierLabel: String = "Q0",
    val autoQualityEnabled: Boolean = true,
)

/**
 * Round07 P0-00: Complete standalone state container for Tab4 (`04 水下世界`).
 * Completely isolated from Tab1–3 V1/AGSL state and lifecycle.
 */
data class Tab04RenderState(
    val lifecycleState: Tab04LifecycleState = Tab04LifecycleState.TAB04_GLES3_INITIALIZING,
    val identity: Tab04RendererIdentity = Tab04RendererIdentity(),
    val sceneParams: Tab04SceneParams = Tab04SceneParams(),
    val performance: Tab04PerformanceSnapshot = Tab04PerformanceSnapshot(),
    val quality: Tab04QualityState = Tab04QualityState(),
    val outputVerified: Boolean = false,
    val firstFrameSubmitted: Boolean = false,
    val immersiveMode: Boolean = false,
    val failureReason: String? = null,
    val initFailure: ShaderUniformContract.InitFailureRecord? = null,
    val lastDiagnostic: WaterScene3DRenderer.DiagnosticSnapshot? = null,
) {
    val isActive: Boolean
        get() = lifecycleState == Tab04LifecycleState.TAB04_GLES3_ACTIVE && outputVerified

    val isFailed: Boolean
        get() = lifecycleState == Tab04LifecycleState.TAB04_GLES3_FAILED

    val isLoading: Boolean
        get() = lifecycleState == Tab04LifecycleState.TAB04_GLES3_INITIALIZING ||
            lifecycleState == Tab04LifecycleState.TAB04_GLES3_RESOURCES_READY ||
            lifecycleState == Tab04LifecycleState.TAB04_GLES3_FIRST_FRAME_SUBMITTED ||
            lifecycleState == Tab04LifecycleState.TAB04_GLES3_OUTPUT_VERIFYING
}
