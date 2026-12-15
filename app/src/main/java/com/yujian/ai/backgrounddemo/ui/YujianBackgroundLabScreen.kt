package com.yujian.ai.backgrounddemo.ui

import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.R
import com.yujian.ai.backgrounddemo.assets.GlobalWaterAssetRepository
import com.yujian.ai.backgrounddemo.assets.GlobalWaterSceneAssets
import com.yujian.ai.backgrounddemo.model.Water3DDebugMode
import com.yujian.ai.backgrounddemo.model.WaterTabId
import com.yujian.ai.backgrounddemo.scene3d.gl.SurfaceOutputImageValidator
import com.yujian.ai.backgrounddemo.scene3d.gl.WaterBackground3DHost
import com.yujian.ai.backgrounddemo.scene3d.gl.WaterGLSurfaceView
import com.yujian.ai.backgrounddemo.scene3d.gl.WaterScene3DRenderer.DebugMode
import com.yujian.ai.backgrounddemo.telemetry.EvidenceCaptureController
import com.yujian.ai.backgrounddemo.telemetry.EvidenceZipExporter
import com.yujian.ai.backgrounddemo.telemetry.EvidenceZipExporterV2
import com.yujian.ai.backgrounddemo.telemetry.V2EvidenceExportCoordinator
import com.yujian.ai.backgrounddemo.telemetry.WaterLabTelemetryRecorder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

@Composable
fun YujianBackgroundLabScreen(
    viewModel: YujianBackgroundLabViewModel = viewModel(),
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val rootView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val telemetryRecorder = remember { WaterLabTelemetryRecorder() }
    var loadedAssets by remember { mutableStateOf<GlobalWaterSceneAssets?>(null) }
    var viewportWidth by remember { mutableIntStateOf(1080) }
    var viewportHeight by remember { mutableIntStateOf(2400) }
    var viewportDensity by remember { mutableFloatStateOf(3f) }
    var tab04Host by remember { mutableStateOf<WaterGLSurfaceView?>(null) }
    val tab04HostRef = remember { java.util.concurrent.atomic.AtomicReference<WaterGLSurfaceView?>(null) }
    val exportScope = rememberCoroutineScope()

    val isTab04 = state.activeTab == WaterTabId.TAB04
    val isImmersive = isTab04 && state.tab04State.immersiveMode

    BackHandler(enabled = isImmersive) {
        viewModel.setTab04ImmersiveMode(false)
    }

    // Round07 P0-08: True Android immersive fullscreen via WindowInsetsControllerCompat with
    // lifecycle-safe system bar restoration on pause/stop/destroy/dispose (never stuck hidden).
    DisposableEffect(lifecycleOwner, isImmersive, rootView) {
        val window = V2EvidenceExportCoordinator.findActivity(context)?.window
        fun applySystemBars(hide: Boolean) {
            if (window == null) return
            val controller = WindowInsetsControllerCompat(window, rootView)
            if (hide) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        applySystemBars(isImmersive)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> applySystemBars(isImmersive)
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> applySystemBars(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (isImmersive) {
                applySystemBars(false)
            }
        }
    }

    LaunchedEffect(state.v1HostAllowed) {
        if (!state.v1HostAllowed) {
            loadedAssets = null
            GlobalWaterAssetRepository.release()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Round07 P0-00 Independent Mounting Contract:
        // WaterBackground3DHost mounts EXCLUSIVELY on TAB04 (never on TAB03!).
        // Keyed ONLY by retryToken — toggling immersiveMode NEVER destroys or recreates the GL host,
        // preserving hostInstanceId, contextGeneration, wave clock, bubbles, and monotonic frameId.
        if (state.tab04HostAllowed) {
            val t4 = state.tab04State
            val t4Params = t4.sceneParams
            key(t4.identity.retryToken) {
                WaterBackground3DHost(
                    modifier = Modifier.fillMaxSize(),
                    outputVerified = t4.outputVerified,
                    debugMode = when (t4Params.debugMode) {
                        Water3DDebugMode.NEUTRAL -> DebugMode.NEUTRAL
                        Water3DDebugMode.DEPTH -> DebugMode.DEPTH
                        Water3DDebugMode.NORMAL -> DebugMode.NORMAL
                        Water3DDebugMode.WIREFRAME -> DebugMode.WIREFRAME
                        Water3DDebugMode.CAUSTICS_ONLY -> DebugMode.CAUSTICS_ONLY
                        Water3DDebugMode.OPTICS_ONLY -> DebugMode.OPTICS_ONLY
                        Water3DDebugMode.VOLUME_LIGHT_ONLY -> DebugMode.VOLUME_LIGHT_ONLY
                    },
                    params = t4Params.toWaterSceneParams(),
                    paused = !t4Params.motionEnabled,
                    seedEpoch = t4Params.seedEpoch,
                    resetEpoch = state.resetEpoch,
                    onReadyEvent = { event -> viewModel.onTab04LifecycleEvent(event) },
                    onReady = { ready, detail -> viewModel.onV2Ready(ready, detail) },
                    onFrameStats = { cpu, first -> viewModel.onV2FrameStats(cpu, first) },
                    onTab04Stats = { cpu, first, fps, p95, activeBubbles, frameId, gpuStatus ->
                        viewModel.onTab04FrameStats(
                            cpuSubmitMs = cpu,
                            firstFrame = first,
                            fps = fps,
                            p95Ms = p95,
                            activeBubbles = activeBubbles,
                            frameId = frameId,
                            gpuTimingStatus = gpuStatus,
                        )
                    },
                    onQuality = { level -> viewModel.onTab04Quality(level) },
                    viewRef = {
                        tab04Host = it
                        tab04HostRef.set(it)
                    },
                    onHostDisposed = { disposed ->
                        if (tab04Host === disposed) tab04Host = null
                        tab04HostRef.compareAndSet(disposed, null)
                    },
                    staticBackgroundMode = state.staticBackgroundMode.code,
                    staticBackgroundParticipation = state.staticBackgroundParticipation.code,
                    v1HostMounted = false,
                )
            }
        }

        // Frozen Tab1–Tab3 V1 renderer host (Canvas / AGSL). Unmounted on Tab4 (Tab4 NEVER uses V1!).
        if (state.v1HostAllowed) {
            WaterBackgroundHost(
                activeTab = state.activeTab,
                parameters = state.activeParameters,
                seedMode = state.seedMode,
                compareOriginalMaster = state.compareOriginalMaster,
                resetEpoch = state.resetEpoch,
                telemetryRecorder = telemetryRecorder,
                onAssetsReady = { loadedAssets = it },
                onTelemetrySnapshot = { viewModel.onTelemetryUpdated(it) },
                onViewportChanged = { w, h, d ->
                    viewportWidth = w
                    viewportHeight = h
                    viewportDensity = d
                },
                suspended = false,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Round07 P0-00: Lightweight loading indicator during Tab4 GLES3 init/verification
        // (never a fake static underwater image).
        if (isTab04 && state.tab04State.isLoading && !isImmersive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x66042A3A), Color(0x88021824)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xCC062D3B),
                    modifier = Modifier.testTag("tab04_loading_indicator"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color(0xFF7BE8FF),
                            strokeWidth = 2.dp,
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.tab04_loading_title),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = state.tab04State.lifecycleState.code,
                                color = Color(0xFFB4F1FF),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }

        // Round07 P0-00: Explicit Tab4 GLES3 failure card with user retry (no silent static fallback).
        if (isTab04 && state.tab04State.isFailed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF041D29)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xEEB32626),
                    modifier = Modifier
                        .padding(24.dp)
                        .clickable { viewModel.retryTab04() }
                        .testTag("tab04_failure_retry"),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.tab04_failure_title),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        val displayReason = state.tab04State.initFailure?.failureReason?.takeIf { it.isNotBlank() }
                            ?: state.tab04State.failureReason
                        displayReason?.let { reason ->
                            Text(
                                text = reason,
                                color = Color(0xFFFFCDD2),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 4,
                            )
                            state.tab04State.initFailure?.let { f ->
                                Text(
                                    text = "lastStage=${f.lastSuccessfulStage} prog=${f.failedProgram}/${f.shaderStage} gl=0x${Integer.toHexString(f.glError)}",
                                    color = Color(0xFFFFE0E0),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(
                            text = stringResource(R.string.tab04_failure_retry),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Top floating tab selector + telemetry pill (hidden completely in Tab4 immersive mode)
        if (!isImmersive) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopTabSwitcherBar(
                    activeTab = state.activeTab,
                    onSelectTab = { viewModel.selectTab(it) },
                )

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.showTelemetryChip) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xCC062D3B),
                            modifier = Modifier
                                .clickable { viewModel.toggleTelemetryChip() }
                                .testTag("fps_telemetry_chip"),
                        ) {
                            val chipText = if (isTab04) {
                                val t4 = state.tab04State
                                String.format(
                                    Locale.US,
                                    "%.0f FPS · %s · %s",
                                    t4.performance.fps,
                                    t4.quality.tierLabel,
                                    t4.lifecycleState.displayLabel,
                                )
                            } else {
                                val t = state.telemetry
                                String.format(
                                    Locale.US,
                                    "%.0f FPS · P95 %.1fms · %s",
                                    t.fps,
                                    t.p95FrameTimeMs,
                                    if (state.compareOriginalMaster) "MASTER_RAW" else t.shaderVariant,
                                )
                            }
                            Text(
                                text = chipText,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isTab04) {
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.setTab04ImmersiveMode(true) },
                                label = {
                                    Text(
                                        text = stringResource(R.string.action_immersive_enter),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = stringResource(R.string.cd_immersive_enter),
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color(0xCC085069),
                                    labelColor = Color.White,
                                    iconColor = Color.White,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tab04_immersive_enter_top"),
                            )
                        } else {
                            FilterChip(
                                selected = state.compareOriginalMaster,
                                enabled = state.compareMasterAllowed,
                                onClick = { viewModel.toggleCompareOriginalMaster() },
                                label = {
                                    Text(
                                        text = stringResource(R.string.compare_original_master),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Compare,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color(0x99062D3B),
                                    labelColor = Color.White,
                                    iconColor = Color.White,
                                    selectedContainerColor = Color(0xFFE0F7FA),
                                    selectedLabelColor = Color(0xFF062D3B),
                                    selectedLeadingIconColor = Color(0xFF062D3B),
                                ),
                                modifier = Modifier.testTag("compare_master_toggle"),
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0x99062D3B),
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleControlsExpanded() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("hud_visibility_toggle"),
                            ) {
                                Icon(
                                    imageVector = if (state.controlsExpanded) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_controls),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom control & diagnostics sheet (hidden completely in Tab4 immersive mode)
        if (!isImmersive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                AnimatedVisibility(visible = state.controlsExpanded) {
                    LabControlSheet(
                        state = state,
                        assets = loadedAssets,
                        onTogglePlayPause = { viewModel.togglePlayPause() },
                        onReset = { viewModel.resetActiveTab() },
                        onToggleSeedMode = { viewModel.toggleSeedMode() },
                        onToggleControlsPanel = { showDiag -> viewModel.setShowDiagnosticsPanel(showDiag) },
                        onExportEvidence = {
                            runCatching {
                                val result = EvidenceZipExporter.export(
                                    context = context,
                                    recorder = telemetryRecorder,
                                    activeTab = state.activeTab,
                                    parameters = state.activeParameters,
                                    seedMode = state.seedMode,
                                    compareMasterOnly = state.compareOriginalMaster,
                                    snapshot = state.telemetry,
                                    manifest = loadedAssets?.manifest,
                                    masterIdentityVerified = loadedAssets?.masterIdentityVerified == true,
                                    cleanPlateVerified = loadedAssets?.cleanPlateVerified == true,
                                    viewportWidth = viewportWidth,
                                    viewportHeight = viewportHeight,
                                    density = viewportDensity,
                                )
                                viewModel.onEvidenceExported(
                                    result,
                                    "已导出 ${result.zipFile.name} (${result.byteSize / 1024} KiB, SHA256: ${result.sha256.take(16)}...)",
                                )
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${BuildConfig.APPLICATION_ID}.fileprovider",
                                    result.zipFile,
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/zip"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(
                                    Intent.createChooser(shareIntent, "分享诊断证据包")
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }.onFailure { err ->
                                telemetryRecorder.recordError("Evidence export failed: ${err.message}")
                                viewModel.onEvidenceExported(null, "导出失败: ${err.message}")
                            }
                        },
                        onUpdateParameters = { transform -> viewModel.updateActiveParameters(transform) },
                        onTab03VersionChange = { viewModel.setTab03Version(it) },
                        onV2DebugModeChange = { viewModel.setTab04DebugMode(it) },
                        onStaticBackgroundModeChange = { viewModel.setStaticBackgroundMode(it) },
                        onV2DriftChange = { viewModel.setTab04DriftEnabled(it) },
                        onV2SceneParamChange = { viewModel.updateV2SceneParams(it) },
                        onTab04SceneParamChange = { viewModel.updateTab04SceneParams(it) },
                        onV2ResetScene = { viewModel.resetTab04() },
                        onExportV2Evidence = {
                            if (!state.evidenceCaptureInProgress) {
                                viewModel.setEvidenceCaptureInProgress(true)
                                exportScope.launch(Dispatchers.Default) {
                                    try {
                                        val saved = viewModel.snapshotUserStateForCapture()
                                        val capturer = object : EvidenceCaptureController.FrameCapturer {
                                            override fun saveUserState() = Unit

                                            override fun applyMode(
                                                spec: EvidenceCaptureController.ShotSpec,
                                                onValidFrame: () -> Unit,
                                            ) {
                                                if (V2EvidenceExportCoordinator.isV1OrMasterShot(spec.name)) {
                                                    viewModel.applyV1CaptureMode(spec.name)
                                                    runBlocking { V2EvidenceExportCoordinator.awaitUiFrame() }
                                                } else {
                                                    viewModel.switchToTab04ForCapture(saved.staticBackgroundMode)
                                                    val liveHost = runBlocking { V2EvidenceExportCoordinator.awaitLiveGlHost { tab04HostRef.get() } }
                                                    liveHost?.beginCaptureSession()
                                                }
                                                onValidFrame()
                                            }

                                            override fun captureCurrentFrame(spec: EvidenceCaptureController.ShotSpec): ByteArray? =
                                                captureCurrentFrameWithMetadata(spec).png

                                            override fun captureCurrentFrameWithMetadata(
                                                spec: EvidenceCaptureController.ShotSpec,
                                            ): EvidenceCaptureController.CapturedFrame {
                                                return if (V2EvidenceExportCoordinator.isV1OrMasterShot(spec.name)) {
                                                    V2EvidenceExportCoordinator.captureV1WindowFrame(rootView, spec)
                                                } else {
                                                    V2EvidenceExportCoordinator.captureV2ModeShotBlocking(tab04HostRef.get(), spec)
                                                }
                                            }

                                            override fun restoreUserState() {
                                                runBlocking {
                                                    V2EvidenceExportCoordinator.endHostCaptureSession(tab04HostRef.get())
                                                }
                                                viewModel.restoreUserStateAfterCapture(saved)
                                            }

                                            override fun abort() {
                                                restoreUserState()
                                            }
                                        }

                                        val controller = EvidenceCaptureController(
                                            capturer = capturer,
                                            imageValidator = { spec, png, meta ->
                                                val isV2Shot = !V2EvidenceExportCoordinator.isV1OrMasterShot(spec.name)
                                                val renderMeta = meta?.let {
                                                    SurfaceOutputImageValidator.RenderMetadata(
                                                        hostInstanceId = it.hostInstanceId,
                                                        contextGeneration = it.contextGeneration,
                                                        surfaceGeneration = it.surfaceGeneration,
                                                        frameId = it.frameId,
                                                        executedPasses = it.executedPasses,
                                                        expectedHostInstanceId = it.hostInstanceId.takeIf { id -> id > 0L },
                                                        expectedContextGeneration = it.contextGeneration.takeIf { g -> g > 0 },
                                                        expectedSurfaceGeneration = it.surfaceGeneration.takeIf { s -> s > 0 },
                                                        glError = it.diagnostic?.glError ?: 0,
                                                        readyStage = it.diagnostic?.readyStage,
                                                    )
                                                }
                                                SurfaceOutputImageValidator.validatePngBytes(
                                                    pngBytes = png,
                                                    metadata = renderMeta,
                                                    profile = SurfaceOutputImageValidator.profileForShot(spec.name),
                                                    requireLiveMetadata = isV2Shot,
                                                )
                                            },
                                        )
                                        var frozenShot05Snapshot: com.yujian.ai.backgrounddemo.telemetry.EvidenceRuntimeSnapshot? = null
                                        val shotResults = controller.runAll(
                                            onValidFrameWait = { spec, cb ->
                                                var ready = false
                                                capturer.applyMode(spec) {
                                                    ready = if (V2EvidenceExportCoordinator.isV1OrMasterShot(spec.name)) {
                                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && rootView.isAttachedToWindow
                                                    } else {
                                                        tab04HostRef.get()?.hasLiveGlSurface() == true
                                                    }
                                                }
                                                cb(ready)
                                            },
                                            onProgress = { _, _ -> },
                                            onShotCaptured = { result, _ ->
                                                if (result.spec.name == "05_TAB03_V2_DEFAULT" && frozenShot05Snapshot == null) {
                                                    frozenShot05Snapshot = result.frozenRuntimeSnapshot ?: runBlocking {
                                                        V2EvidenceExportCoordinator.captureRuntimeSnapshot(
                                                            host = tab04HostRef.get(),
                                                            uiState = viewModel.uiState.value,
                                                            capturedPngs = emptyMap(),
                                                            captureManifest = emptyMap(),
                                                            pure3dShotResult = result,
                                                        )
                                                    }
                                                }
                                            },
                                        )
                                        val manifest = controller.toManifest(shotResults)
                                        val capturedPngs = controller.capturedBytes(shotResults)
                                        val pure3dShotResult = shotResults.firstOrNull { it.spec.name == "05_TAB03_V2_DEFAULT" }
                                        val frozenOrCaptured = frozenShot05Snapshot
                                        val snap = if (frozenOrCaptured != null) {
                                            V2EvidenceExportCoordinator.finalizeFrozenShot05Snapshot(
                                                frozenShot05 = frozenOrCaptured,
                                                fallbackSnapshot = frozenOrCaptured,
                                                capturedPngs = capturedPngs,
                                                captureManifest = manifest,
                                            )
                                        } else {
                                            V2EvidenceExportCoordinator.captureRuntimeSnapshot(
                                                host = tab04HostRef.get(),
                                                uiState = viewModel.uiState.value,
                                                capturedPngs = capturedPngs,
                                                captureManifest = manifest,
                                                pure3dShotResult = pure3dShotResult,
                                            )
                                        }
                                        val result = withContext(Dispatchers.IO) {
                                            EvidenceZipExporterV2.exportImmutable(
                                                context = context,
                                                recorder = telemetryRecorder,
                                                snapshot = snap,
                                            )
                                        }
                                        val capturedCount = shotResults.count { it.status == "CAPTURED" }
                                        withContext(Dispatchers.Main) {
                                            viewModel.onEvidenceExported(
                                                null,
                                                "已导出 Tab4 3D Evidence: ${result.zipFile.name} (截图 $capturedCount/${shotResults.size}, ${result.entryCount} 条目, ${result.byteSize / 1024} KiB)",
                                            )
                                            runCatching {
                                                val uri = FileProvider.getUriForFile(
                                                    context, "${BuildConfig.APPLICATION_ID}.fileprovider", result.zipFile,
                                                )
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/zip"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(shareIntent, "分享 Tab4 3D 诊断证据包")
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                )
                                            }
                                        }
                                    } catch (err: Throwable) {
                                        telemetryRecorder.recordError("Tab4 Evidence export failed: ${err.message}")
                                        withContext(Dispatchers.Main) {
                                            viewModel.onEvidenceExported(null, "Tab4 导出失败: ${err.message}")
                                        }
                                    } finally {
                                        viewModel.setEvidenceCaptureInProgress(false)
                                    }
                                }
                            }
                        },
                        onEnterImmersive = { viewModel.setTab04ImmersiveMode(true) },
                    )
                }

                if (!state.controlsExpanded) {
                    Surface(
                        onClick = { viewModel.toggleControlsExpanded() },
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xAA062D3B),
                        modifier = Modifier
                            .padding(bottom = 24.dp)
                            .heightIn(min = 48.dp)
                            .testTag("expand_hud_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.cd_toggle_controls),
                                tint = Color.White,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${state.activeTab.title} · 展开控制栏",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        // Round07 P0-08: Minimal low-interference exit pill in true fullscreen immersive mode
        if (isImmersive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(16.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                Surface(
                    onClick = { viewModel.setTab04ImmersiveMode(false) },
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0x73041E2B),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tab04_immersive_exit"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = stringResource(R.string.cd_immersive_exit),
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.action_immersive_exit),
                            color = Color.White.copy(alpha = 0.92f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopTabSwitcherBar(
    activeTab: WaterTabId,
    onSelectTab: (WaterTabId) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xB8062D3B),
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            WaterTabId.entries.forEach { tab ->
                val selected = tab == activeTab
                val tag = when (tab) {
                    WaterTabId.TAB01 -> "tab_01_button"
                    WaterTabId.TAB02 -> "tab_02_button"
                    WaterTabId.TAB03 -> "tab_03_button"
                    WaterTabId.TAB04 -> "tab_04_button"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) Color(0xFFE5FAFF) else Color.Transparent,
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .testTag(tag),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.shortTitle,
                        color = if (selected) Color(0xFF043242) else Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
