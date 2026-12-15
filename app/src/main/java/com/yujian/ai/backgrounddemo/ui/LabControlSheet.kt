package com.yujian.ai.backgrounddemo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.yujian.ai.backgrounddemo.assets.GlobalWaterSceneAssets
import com.yujian.ai.backgrounddemo.model.Tab03Version
import com.yujian.ai.backgrounddemo.model.Tab04LifecycleState
import com.yujian.ai.backgrounddemo.model.Tab04SceneParams
import com.yujian.ai.backgrounddemo.model.Water3DDebugMode
import com.yujian.ai.backgrounddemo.model.WaterTabId
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabControlSheet(
    state: WaterLabUiState,
    assets: GlobalWaterSceneAssets?,
    onTogglePlayPause: () -> Unit,
    onReset: () -> Unit,
    onToggleSeedMode: () -> Unit,
    onToggleControlsPanel: (Boolean) -> Unit,
    onExportEvidence: () -> Unit,
    onUpdateParameters: ((com.yujian.ai.backgrounddemo.model.WaterRenderParameters) -> com.yujian.ai.backgrounddemo.model.WaterRenderParameters) -> Unit,
    onTab03VersionChange: (Tab03Version) -> Unit = {},
    onV2DebugModeChange: (Water3DDebugMode) -> Unit = {},
    onStaticBackgroundModeChange: (com.yujian.ai.backgrounddemo.model.StaticBackgroundMode) -> Unit = {},
    onV2DriftChange: (Boolean) -> Unit = {},
    onV2SceneParamChange: ((com.yujian.ai.backgrounddemo.scene3d.WaterSceneParams) -> com.yujian.ai.backgrounddemo.scene3d.WaterSceneParams) -> Unit = {},
    onTab04SceneParamChange: ((Tab04SceneParams) -> Tab04SceneParams) -> Unit = {},
    onV2ResetScene: () -> Unit = {},
    onExportV2Evidence: () -> Unit = {},
    onEnterImmersive: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isTab04 = state.activeTab == WaterTabId.TAB04
    val params = state.activeParameters
    val panelBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
    val panelBorder = Color.White.copy(alpha = 0.45f)

    Surface(
        modifier = modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        shape = RoundedCornerShape(24.dp),
        color = panelBg,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, panelBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            // Transport & Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("play_pause_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = if (params.motionEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (params.motionEnabled) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                    )
                }

                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reset_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_reset_params),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_reset))
                }

                Spacer(Modifier.weight(1f))

                FilterChip(
                    selected = !state.showDiagnosticsPanel,
                    onClick = { onToggleControlsPanel(false) },
                    label = { Text("参数") },
                    leadingIcon = { Icon(Icons.Rounded.Tune, null, Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("mode_params_chip"),
                )
                FilterChip(
                    selected = state.showDiagnosticsPanel,
                    onClick = { onToggleControlsPanel(true) },
                    label = { Text("诊断") },
                    leadingIcon = { Icon(Icons.Rounded.Analytics, null, Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("mode_diagnostics_chip"),
                )
            }

            Spacer(Modifier.height(8.dp))

            AnimatedVisibility(visible = !state.showDiagnosticsPanel) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 270.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isTab04) {
                        Tab04ControlsSection(
                            state = state,
                            onToggleSeedMode = onToggleSeedMode,
                            onEnterImmersive = onEnterImmersive,
                            onV2DebugModeChange = onV2DebugModeChange,
                            onV2DriftChange = onV2DriftChange,
                            onTab04SceneParamChange = onTab04SceneParamChange,
                            onV2ResetScene = onV2ResetScene,
                            onExportV2Evidence = onExportV2Evidence,
                        )
                    } else {
                        Tab1To3LegacyControlsSection(
                            state = state,
                            onToggleSeedMode = onToggleSeedMode,
                            onUpdateParameters = onUpdateParameters,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = state.showDiagnosticsPanel) {
                DiagnosticsSubPanel(
                    state = state,
                    assets = assets,
                    onToggleAutoDegrade = { v -> onUpdateParameters { it.copy(autoDegradeEnabled = v) } },
                    onExportEvidence = if (isTab04) onExportV2Evidence else onExportEvidence,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tab04ControlsSection(
    state: WaterLabUiState,
    onToggleSeedMode: () -> Unit,
    onEnterImmersive: () -> Unit,
    onV2DebugModeChange: (Water3DDebugMode) -> Unit,
    onV2DriftChange: (Boolean) -> Unit,
    onTab04SceneParamChange: ((Tab04SceneParams) -> Tab04SceneParams) -> Unit,
    onV2ResetScene: () -> Unit,
    onExportV2Evidence: () -> Unit,
) {
    val t4 = state.tab04State
    val sp = t4.sceneParams

    Button(
        onClick = onEnterImmersive,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("tab04_immersive_enter"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Fullscreen,
            contentDescription = stringResource(R.string.cd_immersive_enter),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.action_immersive_enter),
            fontWeight = FontWeight.SemiBold,
        )
    }

    Text(
        text = when (t4.lifecycleState) {
            Tab04LifecycleState.TAB04_GLES3_ACTIVE ->
                "Tab4 GLES3 3D · ACTIVE · ${t4.quality.tierLabel} · CPU ${String.format(Locale.US, "%.2f", t4.performance.cpuSubmitMs)}ms · 气泡 ${t4.performance.activeBubbleCount}"
            Tab04LifecycleState.TAB04_GLES3_FAILED ->
                "Tab4 GLES3 3D · FAILED (${t4.failureReason ?: "初始化失败"})"
            else ->
                "Tab4 GLES3 3D · ${t4.lifecycleState.code}"
        },
        style = MaterialTheme.typography.labelSmall,
        color = when (t4.lifecycleState) {
            Tab04LifecycleState.TAB04_GLES3_ACTIVE -> Color(0xFF00796B)
            Tab04LifecycleState.TAB04_GLES3_FAILED -> Color(0xFFB32626)
            else -> Color(0xFFB07119)
        },
        modifier = Modifier.testTag("tab04_renderer_status_label"),
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FilterChip(
            selected = state.seedMode == com.yujian.ai.backgrounddemo.model.SeedMode.DETERMINISTIC,
            onClick = onToggleSeedMode,
            label = { Text(state.seedMode.label, style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.testTag("seed_mode_toggle"),
        )
        FilterChip(
            selected = sp.driftEnabled,
            onClick = { onV2DriftChange(!sp.driftEnabled) },
            label = { Text("相机微漂移", style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.testTag("v2_drift_toggle"),
        )
        Water3DDebugMode.entries.forEach { mode ->
            FilterChip(
                selected = sp.debugMode == mode,
                onClick = { onV2DebugModeChange(mode) },
                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("v2_debug_${mode.name}"),
            )
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

    LabSwitchRow(
        label = "三维上升水泡 (${t4.performance.activeBubbleCount} 活跃)",
        checked = sp.bubblesEnabled,
        testTag = "bubbles_switch",
        onCheckedChange = { v -> onTab04SceneParamChange { it.copy(bubblesEnabled = v) } },
    )
    if (sp.bubblesEnabled) {
        LabSliderRow(
            label = "水泡密度",
            value = sp.bubbleDensity,
            range = 0f..1f,
            display = "${(sp.bubbleDensity * 36f).toInt()} 颗",
            testTag = "bubble_density_slider",
            onValueChange = { v -> onTab04SceneParamChange { it.copy(bubbleDensity = v) } },
        )
        LabSliderRow(
            label = "水泡浮力速度",
            value = sp.bubbleSpeed,
            range = 0.3f..2.0f,
            display = String.format(Locale.US, "%.2fx", sp.bubbleSpeed),
            testTag = "bubble_speed_slider",
            onValueChange = { v -> onTab04SceneParamChange { it.copy(bubbleSpeed = v) } },
        )
    }

    LabSwitchRow(
        label = "动态阳光体积光",
        checked = sp.sunlightEnabled && sp.volumetricEnabled,
        testTag = "sunlight_switch",
        onCheckedChange = { v ->
            onTab04SceneParamChange { it.copy(sunlightEnabled = v, volumetricEnabled = v) }
        },
    )
    if (sp.sunlightEnabled && sp.volumetricEnabled) {
        LabSliderRow(
            label = "体积光强度",
            value = sp.volumetricStrength,
            range = 0f..2f,
            display = String.format(Locale.US, "%.2f", sp.volumetricStrength),
            testTag = "v2_volumetric_slider",
            onValueChange = { v -> onTab04SceneParamChange { it.copy(volumetricStrength = v) } },
        )
        LabSliderRow(
            label = "主光源强度",
            value = sp.lightIntensity,
            range = 0f..4f,
            display = String.format(Locale.US, "%.2f", sp.lightIntensity),
            testTag = "v2_light_slider",
            onValueChange = { v -> onTab04SceneParamChange { it.copy(lightIntensity = v) } },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(1.0f, 0.75f, 0.5f, 0.25f).forEach { scale ->
                FilterChip(
                    selected = kotlin.math.abs(sp.volumetricScale - scale) < 0.01f,
                    onClick = { onTab04SceneParamChange { it.copy(volumetricScale = scale) } },
                    label = { Text("体积 ${scale}x", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("v2_vol_scale_${scale}"),
                )
            }
        }
        LabSliderRow(
            label = "体积光采样步数",
            value = sp.volumetricSteps.toFloat(),
            range = 4f..16f,
            display = "${sp.volumetricSteps} 步",
            testTag = "v2_vol_steps_slider",
            onValueChange = { v -> onTab04SceneParamChange { it.copy(volumetricSteps = v.toInt()) } },
        )
    }

    LabSwitchRow(
        label = "水底物理焦散",
        checked = sp.causticsEnabled,
        testTag = "caustics_switch",
        onCheckedChange = { v -> onTab04SceneParamChange { it.copy(causticsEnabled = v) } },
    )
    if (sp.causticsEnabled) {
        LabSliderRow(
            label = "焦散强度",
            value = sp.causticsStrength,
            range = 0f..2f,
            display = String.format(Locale.US, "%.2f", sp.causticsStrength),
            testTag = "v2_caustics_slider",
            onValueChange = { v -> onTab04SceneParamChange { it.copy(causticsStrength = v) } },
        )
    }

    LabSliderRow(
        label = "相机 FOV",
        value = sp.fovDegrees,
        range = 35f..85f,
        display = "${sp.fovDegrees.toInt()}°",
        testTag = "v2_fov_slider",
        onValueChange = { v -> onTab04SceneParamChange { it.copy(fovDegrees = v) } },
    )
    LabSliderRow(
        label = "水面细节法线",
        value = sp.detailNormal,
        range = 0f..1f,
        display = String.format(Locale.US, "%.2f", sp.detailNormal),
        testTag = "v2_detail_normal_slider",
        onValueChange = { v -> onTab04SceneParamChange { it.copy(detailNormal = v) } },
    )
    LabSliderRow(
        label = "Fresnel 强度",
        value = sp.fresnel,
        range = 0f..2f,
        display = String.format(Locale.US, "%.2f", sp.fresnel),
        testTag = "v2_fresnel_slider",
        onValueChange = { v -> onTab04SceneParamChange { it.copy(fresnel = v) } },
    )
    LabSliderRow(
        label = "折射强度",
        value = sp.refraction,
        range = 0f..1f,
        display = String.format(Locale.US, "%.2f", sp.refraction),
        testTag = "v2_refraction_slider",
        onValueChange = { v -> onTab04SceneParamChange { it.copy(refraction = v) } },
    )
    LabSliderRow(
        label = "高光",
        value = sp.specular,
        range = 0f..2f,
        display = String.format(Locale.US, "%.2f", sp.specular),
        testTag = "v2_specular_slider",
        onValueChange = { v -> onTab04SceneParamChange { it.copy(specular = v) } },
    )
    LabSliderRow(
        label = "水体清澈度",
        value = sp.clarity,
        range = 0.2f..3f,
        display = String.format(Locale.US, "%.2f", sp.clarity),
        testTag = "v2_clarity_slider",
        onValueChange = { v -> onTab04SceneParamChange { it.copy(clarity = v) } },
    )

    OutlinedButton(
        onClick = onV2ResetScene,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("v2_reset_scene_button"),
        shape = RoundedCornerShape(14.dp),
    ) { Text("恢复水下高保真默认参数") }

    Button(
        onClick = onExportV2Evidence,
        enabled = !state.evidenceCaptureInProgress,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("v2_export_evidence_button"),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(
            if (state.evidenceCaptureInProgress) "CAPTURING 15 SHOTS & EXPORTING…"
            else "EXPORT TAB4 3D EVIDENCE",
        )
    }
}

/**
 * Frozen Tab1–Tab3 V1 controls (zero regression; Tab3 remains strictly on original AGSL/Canvas).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tab1To3LegacyControlsSection(
    state: WaterLabUiState,
    onToggleSeedMode: () -> Unit,
    onUpdateParameters: ((com.yujian.ai.backgrounddemo.model.WaterRenderParameters) -> com.yujian.ai.backgrounddemo.model.WaterRenderParameters) -> Unit,
) {
    val params = state.activeParameters
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FilterChip(
            selected = state.seedMode == com.yujian.ai.backgrounddemo.model.SeedMode.DETERMINISTIC,
            onClick = onToggleSeedMode,
            label = { Text(state.seedMode.label) },
            modifier = Modifier.testTag("seed_mode_toggle"),
        )
        if (state.activeTab == WaterTabId.TAB03) {
            listOf(1.0f, 0.75f, 0.5f).forEach { scale ->
                FilterChip(
                    selected = kotlin.math.abs(params.resolutionScale - scale) < 0.05f,
                    onClick = { onUpdateParameters { it.copy(resolutionScale = scale) } },
                    label = { Text("Res ${scale}x") },
                    modifier = Modifier.testTag("res_scale_${scale}"),
                )
            }
        }
        FilterChip(
            selected = params.targetFpsCap == 30,
            onClick = {
                onUpdateParameters {
                    it.copy(targetFpsCap = if (it.targetFpsCap == 30) 60 else 30)
                }
            },
            label = { Text("${params.targetFpsCap} FPS") },
            modifier = Modifier.testTag("fps_cap_toggle"),
        )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

    LabSwitchRow(
        label = "动画时钟 (${if (params.motionEnabled) "运行" else "已暂停"})",
        checked = params.motionEnabled,
        testTag = "motion_switch",
        onCheckedChange = { v -> onUpdateParameters { it.copy(motionEnabled = v) } },
    )
    LabSwitchRow(
        label = "气泡生态 (活跃 ${state.telemetry.activeBubbleCount})",
        checked = params.bubblesEnabled,
        testTag = "bubbles_switch",
        onCheckedChange = { v -> onUpdateParameters { it.copy(bubblesEnabled = v) } },
    )
    if (params.bubblesEnabled) {
        LabSliderRow(
            label = "气泡密度",
            value = params.bubbleDensity,
            range = 0f..1f,
            display = "${params.resolvedBubbleCount(state.activeTab)} 颗",
            testTag = "bubble_density_slider",
            onValueChange = { v -> onUpdateParameters { it.copy(bubbleDensity = v) } },
        )
        LabSliderRow(
            label = "气泡上浮速度",
            value = params.bubbleSpeed,
            range = 0.3f..2.0f,
            display = String.format(Locale.US, "%.2fx", params.bubbleSpeed),
            testTag = "bubble_speed_slider",
            onValueChange = { v -> onUpdateParameters { it.copy(bubbleSpeed = v) } },
        )
    }

    if (state.activeTab != WaterTabId.TAB01) {
        LabSwitchRow(
            label = "右上阳光动态调制",
            checked = params.sunlightEnabled,
            testTag = "sunlight_switch",
            onCheckedChange = { v -> onUpdateParameters { it.copy(sunlightEnabled = v) } },
        )
        if (params.sunlightEnabled) {
            LabSliderRow(
                label = "阳光强度",
                value = params.sunlightStrength,
                range = 0f..1f,
                display = String.format(Locale.US, "%.2f", params.sunlightStrength),
                testTag = "sunlight_strength_slider",
                onValueChange = { v -> onUpdateParameters { it.copy(sunlightStrength = v) } },
            )
        }

        LabSwitchRow(
            label = "底部动态焦散",
            checked = params.causticsEnabled,
            testTag = "caustics_switch",
            onCheckedChange = { v -> onUpdateParameters { it.copy(causticsEnabled = v) } },
        )
        if (params.causticsEnabled) {
            LabSliderRow(
                label = "焦散强度",
                value = params.causticsStrength,
                range = 0f..1f,
                display = String.format(Locale.US, "%.2f", params.causticsStrength),
                testTag = "caustics_strength_slider",
                onValueChange = { v -> onUpdateParameters { it.copy(causticsStrength = v) } },
            )
        }

        LabSwitchRow(
            label = "水体局部折射",
            checked = params.refractionEnabled,
            testTag = "refraction_switch",
            onCheckedChange = { v -> onUpdateParameters { it.copy(refractionEnabled = v) } },
        )
        if (params.refractionEnabled) {
            LabSliderRow(
                label = "折射强度",
                value = params.refractionStrength,
                range = 0f..1f,
                display = String.format(Locale.US, "%.2f", params.refractionStrength),
                testTag = "refraction_strength_slider",
                onValueChange = { v -> onUpdateParameters { it.copy(refractionStrength = v) } },
            )
        }
    }
}

@Composable
private fun DiagnosticsSubPanel(
    state: WaterLabUiState,
    assets: GlobalWaterSceneAssets?,
    onToggleAutoDegrade: (Boolean) -> Unit,
    onExportEvidence: () -> Unit,
) {
    val isTab04 = state.activeTab == WaterTabId.TAB04
    val t = state.telemetry
    val t4 = state.tab04State
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (isTab04) {
            Text(
                text = "渲染路径: ${t4.lifecycleState.code}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Host#${t4.identity.hostInstanceId} · ctxGen=${t4.identity.contextGeneration} · surfGen=${t4.identity.surfaceGeneration} · 档位 ${t4.quality.tierLabel}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = String.format(
                    Locale.US,
                    "FPS: %.1f · P95: %.2f ms · CPU提交: %.2f ms · 活跃3D水泡: %d",
                    t4.performance.fps,
                    t4.performance.p95FrameTimeMs,
                    t4.performance.cpuSubmitMs,
                    t4.performance.activeBubbleCount,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "GPU Timer: ${t4.performance.gpuTimingStatus} · 输出校验: ${if (t4.outputVerified) "PIXELCOPY_VERIFIED" else "PENDING"}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "静态底图隔离: Tab4 独立 GLES3 (V1 未挂载)",
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Text(
                text = "渲染路径: ${t.renderPath.code}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Shader: ${t.shaderVariant} · 降级: ${t.degradationLevel.label} (${t.degradationTransitions}次)",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = String.format(
                    Locale.US,
                    "FPS: %.1f · P50: %.2f ms · P95: %.2f ms · Jank: %d",
                    t.fps,
                    t.p50FrameTimeMs,
                    t.p95FrameTimeMs,
                    t.jankCount,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "内存 PSS: ${t.totalPssKb / 1024} MiB · Heap: ${t.javaHeapKb / 1024} MiB · 温度: ${t.temperatureCelsius?.let { "${it}°C" } ?: "N/A"}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "母版校验: ${if (assets?.masterIdentityVerified == true) "SHA256 PASS (934x1685)" else "CHECKING"} · Clean Plate: ${if (assets?.cleanPlateVerified == true) "VERIFIED" else "CHECKING"}",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Button(
            onClick = onExportEvidence,
            enabled = !state.evidenceCaptureInProgress,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("export_evidence_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
            ),
        ) {
            Icon(Icons.Rounded.Archive, contentDescription = stringResource(R.string.cd_export_evidence))
            Spacer(Modifier.width(8.dp))
            Text(
                if (isTab04) "EXPORT TAB4 3D EVIDENCE"
                else stringResource(R.string.action_export_evidence),
            )
        }

        if (!isTab04) {
            LabSwitchRow(
                label = "性能不足自动降级策略",
                checked = state.activeParameters.autoDegradeEnabled,
                testTag = "auto_degrade_switch",
                onCheckedChange = onToggleAutoDegrade,
            )
        }

        state.exportMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(8.dp),
            )
        }
    }
}

@Composable
private fun LabSwitchRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun LabSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(display, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}
