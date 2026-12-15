package com.yujian.ai.backgrounddemo.scene3d

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.yujian.ai.backgrounddemo.model.EffectiveRenderer
import com.yujian.ai.backgrounddemo.model.Tab03Version
import com.yujian.ai.backgrounddemo.model.Tab04LifecycleState
import com.yujian.ai.backgrounddemo.model.WaterTabId
import com.yujian.ai.backgrounddemo.scene3d.bubbles.BubbleDepthLayer
import com.yujian.ai.backgrounddemo.scene3d.bubbles.WaterBubble3DSystem
import com.yujian.ai.backgrounddemo.scene3d.geometry.Vec3
import com.yujian.ai.backgrounddemo.scene3d.gl.GLShaderSource
import com.yujian.ai.backgrounddemo.scene3d.gl.V2FirstFrameState
import com.yujian.ai.backgrounddemo.scene3d.gl.V2LifecycleEvent
import com.yujian.ai.backgrounddemo.scene3d.gl.V2ReadyEvent
import com.yujian.ai.backgrounddemo.scene3d.gl.WaterScene3DRenderer
import com.yujian.ai.backgrounddemo.scene3d.optics.WaterOpticalCausality
import com.yujian.ai.backgrounddemo.telemetry.EvidenceRuntimeSnapshot
import com.yujian.ai.backgrounddemo.telemetry.EvidenceZipExporterV2
import com.yujian.ai.backgrounddemo.telemetry.WaterLabTelemetryRecorder
import com.yujian.ai.backgrounddemo.ui.YujianBackgroundLabViewModel
import java.util.zip.ZipFile
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Round07 FINAL verification suite:
 * - P0-00: Independent Tab4 architecture, 7-state lifecycle, PixelCopy verification gate, Tab3 freeze.
 * - P0-01..P0-07: Real 3D underwater depth, surface optics, continuous rising bubbles, volumetric light, caustics.
 * - P0-08: Immersive fullscreen mode toggle without recreating Tab4 GL host; 30x switch & toggle stress.
 * - P0-09..P0-11: Dynamic evidence metadata export without fabricating real-device captures.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Tab04Round07UnderwaterAndImmersiveTest {

    private fun event(
        ev: V2LifecycleEvent,
        hostId: Long = 4001L,
        ctxGen: Int = 1,
        surfGen: Int = 1,
        seq: Int = 1,
        reason: String = ev.name,
        firstFrameState: V2FirstFrameState = ev.defaultFirstFrameState(),
    ): V2ReadyEvent = V2ReadyEvent(
        event = ev,
        hostInstanceId = hostId,
        contextGeneration = ctxGen,
        surfaceGeneration = surfGen,
        sequence = seq,
        timestampNanos = seq.toLong() * 1_000_000L,
        reason = reason,
        firstFrameState = firstFrameState,
    )

    @Test
    fun `P0-00 Tab4 lifecycle advances strictly through all 7 states and requires PixelCopy verification`() {
        val vm = YujianBackgroundLabViewModel()
        vm.selectTab(WaterTabId.TAB04)

        assertEquals(WaterTabId.TAB04, vm.uiState.value.activeTab)
        assertFalse("Tab4 must never mount V1 static background host", vm.uiState.value.v1HostAllowed)
        assertTrue("Tab4 must allow independent GLES3 host", vm.uiState.value.tab04HostAllowed)
        assertEquals(Tab04LifecycleState.TAB04_GLES3_INITIALIZING, vm.uiState.value.tab04State.lifecycleState)
        assertFalse(vm.uiState.value.tab04State.isActive)

        // 1. RESOURCES_READY
        vm.onTab04LifecycleEvent(event(V2LifecycleEvent.RESOURCES_READY, seq = 1))
        assertEquals(Tab04LifecycleState.TAB04_GLES3_RESOURCES_READY, vm.uiState.value.tab04State.lifecycleState)
        assertFalse(vm.uiState.value.tab04State.isActive)

        // 2. FIRST_FRAME_SUBMITTED (submit != verified active)
        vm.onTab04LifecycleEvent(
            event(V2LifecycleEvent.FIRST_FRAME_SUBMITTED, seq = 2, firstFrameState = V2FirstFrameState.FIRST_FRAME_SUBMITTED),
        )
        assertEquals(Tab04LifecycleState.TAB04_GLES3_FIRST_FRAME_SUBMITTED, vm.uiState.value.tab04State.lifecycleState)
        assertTrue(vm.uiState.value.tab04State.firstFrameSubmitted)
        assertFalse("First frame submitted must NOT mark Tab4 active before PixelCopy", vm.uiState.value.tab04State.isActive)

        // 3. OUTPUT_VERIFYING
        vm.onTab04LifecycleEvent(
            event(V2LifecycleEvent.FIRST_FRAME_SUBMITTED, seq = 3, firstFrameState = V2FirstFrameState.SURFACE_OUTPUT_VERIFYING),
        )
        assertEquals(Tab04LifecycleState.TAB04_GLES3_OUTPUT_VERIFYING, vm.uiState.value.tab04State.lifecycleState)
        assertFalse(vm.uiState.value.tab04State.isActive)

        // 4. OUTPUT_VERIFIED -> TAB04_GLES3_ACTIVE
        vm.onTab04LifecycleEvent(event(V2LifecycleEvent.OUTPUT_VERIFIED, seq = 4))
        assertEquals(Tab04LifecycleState.TAB04_GLES3_ACTIVE, vm.uiState.value.tab04State.lifecycleState)
        assertTrue(vm.uiState.value.tab04State.isActive)
        assertTrue(vm.uiState.value.tab04State.outputVerified)
        assertEquals(EffectiveRenderer.TAB04_GLES3_ACTIVE, vm.uiState.value.actualRenderer)

        // Stale generation event must be rejected
        vm.onTab04LifecycleEvent(event(V2LifecycleEvent.FAILED, ctxGen = 0, surfGen = 1, seq = 5, reason = "STALE_CTX"))
        assertEquals(Tab04LifecycleState.TAB04_GLES3_ACTIVE, vm.uiState.value.tab04State.lifecycleState)

        // 5. RELEASED
        vm.onTab04LifecycleEvent(event(V2LifecycleEvent.RELEASED, seq = 6))
        assertEquals(Tab04LifecycleState.TAB04_GLES3_RELEASED, vm.uiState.value.tab04State.lifecycleState)

        // Retired host must be rejected permanently
        vm.onTab04LifecycleEvent(event(V2LifecycleEvent.OUTPUT_VERIFIED, hostId = 4001L, seq = 7))
        assertEquals(Tab04LifecycleState.TAB04_GLES3_RELEASED, vm.uiState.value.tab04State.lifecycleState)
    }

    @Test
    fun `P0-00 Tab4 failure never falls back to V1 static background and retry increments retryToken`() {
        val vm = YujianBackgroundLabViewModel()
        vm.selectTab(WaterTabId.TAB04)
        val initialToken = vm.uiState.value.tab04State.identity.retryToken

        vm.onTab04LifecycleEvent(event(V2LifecycleEvent.FAILED, hostId = 5001L, reason = "SHADER_COMPILE_FAIL"))
        assertEquals(Tab04LifecycleState.TAB04_GLES3_FAILED, vm.uiState.value.tab04State.lifecycleState)
        assertEquals(EffectiveRenderer.TAB04_GLES3_FAILED, vm.uiState.value.actualRenderer)
        assertFalse("Tab4 failure must NEVER mount V1 background", vm.uiState.value.v1HostAllowed)
        assertFalse("Failed Tab4 host must unmount until user retries", vm.uiState.value.tab04HostAllowed)

        vm.retryTab04()
        assertEquals(Tab04LifecycleState.TAB04_GLES3_INITIALIZING, vm.uiState.value.tab04State.lifecycleState)
        assertEquals(initialToken + 1, vm.uiState.value.tab04State.identity.retryToken)
        assertTrue(vm.uiState.value.tab04HostAllowed)
        assertFalse(vm.uiState.value.v1HostAllowed)
    }

    @Test
    fun `Tab3 is strictly frozen to V1 AGSL and Tab1 to Tab3 never mount Tab4 GLES3 host`() {
        val vm = YujianBackgroundLabViewModel()

        // Tab1
        vm.selectTab(WaterTabId.TAB01)
        assertTrue(vm.uiState.value.v1HostAllowed)
        assertFalse(vm.uiState.value.tab04HostAllowed)
        assertEquals(EffectiveRenderer.TAB01_V1_CANVAS, vm.uiState.value.actualRenderer)

        // Tab2
        vm.selectTab(WaterTabId.TAB02)
        assertTrue(vm.uiState.value.v1HostAllowed)
        assertFalse(vm.uiState.value.tab04HostAllowed)
        assertEquals(EffectiveRenderer.TAB02_V1_AGSL, vm.uiState.value.actualRenderer)

        // Tab3 frozen to AGSL even if legacy setTab03Version(V2) is invoked
        vm.selectTab(WaterTabId.TAB03)
        vm.setTab03Version(Tab03Version.V2)
        assertEquals(Tab03Version.V1, vm.uiState.value.tab03Version)
        assertEquals(EffectiveRenderer.TAB03_V1_AGSL, vm.uiState.value.actualRenderer)
        assertTrue("Tab3 must keep V1 AGSL host mounted", vm.uiState.value.v1HostAllowed)
        assertFalse("Tab3 must NEVER mount WaterBackground3DHost", vm.uiState.value.tab04HostAllowed)

        // Tab4 immersive mode cannot activate on Tab3
        vm.setTab04ImmersiveMode(true)
        assertFalse(vm.uiState.value.tab04State.immersiveMode)
    }

    @Test
    fun `P0-08 30x immersive enter-exit cycles preserve Tab4 host identity and 30x tab switches stay clean`() {
        val vm = YujianBackgroundLabViewModel()
        vm.selectTab(WaterTabId.TAB04)
        vm.onTab04LifecycleEvent(event(V2LifecycleEvent.OUTPUT_VERIFIED, hostId = 6001L, ctxGen = 2, surfGen = 3, seq = 1))
        assertTrue(vm.uiState.value.tab04State.isActive)

        val retryTokenBefore = vm.uiState.value.tab04State.identity.retryToken
        repeat(30) {
            vm.setTab04ImmersiveMode(true)
            assertTrue(vm.uiState.value.tab04State.immersiveMode)
            assertEquals(6001L, vm.uiState.value.tab04State.identity.hostInstanceId)
            assertEquals(2, vm.uiState.value.tab04State.identity.contextGeneration)
            assertEquals(retryTokenBefore, vm.uiState.value.tab04State.identity.retryToken)

            vm.setTab04ImmersiveMode(false)
            assertFalse(vm.uiState.value.tab04State.immersiveMode)
            assertEquals(6001L, vm.uiState.value.tab04State.identity.hostInstanceId)
            assertEquals(retryTokenBefore, vm.uiState.value.tab04State.identity.retryToken)
        }

        // Entering immersive then leaving Tab4 must auto-exit immersive and isolate Tab1-3
        vm.setTab04ImmersiveMode(true)
        assertTrue(vm.uiState.value.tab04State.immersiveMode)
        vm.selectTab(WaterTabId.TAB03)
        assertFalse("Leaving Tab4 must auto-exit immersive mode", vm.uiState.value.tab04State.immersiveMode)
        assertEquals(EffectiveRenderer.TAB03_V1_AGSL, vm.uiState.value.actualRenderer)

        // 30x rapid Tab1->Tab2->Tab3->Tab4 switches
        val tabs = listOf(WaterTabId.TAB01, WaterTabId.TAB02, WaterTabId.TAB03, WaterTabId.TAB04)
        repeat(30) { idx ->
            val target = tabs[idx % tabs.size]
            vm.selectTab(target)
            assertEquals(target, vm.uiState.value.activeTab)
            if (target == WaterTabId.TAB04) {
                assertFalse(vm.uiState.value.v1HostAllowed)
                assertTrue(vm.uiState.value.tab04HostAllowed)
            } else {
                assertTrue(vm.uiState.value.v1HostAllowed)
                assertFalse(vm.uiState.value.tab04HostAllowed)
            }
        }
    }

    @Test
    fun `P0-04 3D bubbles stratify foreground-midground-farground, rise smoothly, wobble, recycle, and clamp pause dt`() {
        val sys = WaterBubble3DSystem(maxCapacity = 48, seed = 0x7777L)
        val scene = WaterScene3D()
        sys.reset(32)

        val active = sys.activeBubbles()
        assertEquals(32, active.size)

        // Depth layer stratification & near-large / far-small world radius distribution
        val dist = sys.depthLayerDistribution()
        assertTrue("Foreground bubbles must exist", (dist[BubbleDepthLayer.FOREGROUND] ?: 0) > 0)
        assertTrue("Midground bubbles must exist", (dist[BubbleDepthLayer.MIDGROUND] ?: 0) > 0)
        assertTrue("Farground bubbles must exist", (dist[BubbleDepthLayer.FARGROUND] ?: 0) > 0)

        val avgFgRadius = active.filter { it.depthLayer == BubbleDepthLayer.FOREGROUND }.map { it.worldRadius }.average()
        val avgFarRadius = active.filter { it.depthLayer == BubbleDepthLayer.FARGROUND }.map { it.worldRadius }.average()
        assertTrue("Foreground radii ($avgFgRadius) should exceed farground radii ($avgFarRadius)", avgFgRadius > avgFarRadius)

        // Track continuous upward rise & lateral wobble over 2 seconds (120 steps @ 60fps)
        val initialPositions = active.associate { it.id to it.worldPosition }
        var t = 0f
        repeat(120) {
            t += 1f / 60f
            sys.update(t, target = 32, speedMultiplier = 1.05f)
        }
        val after2s = sys.activeBubbles()
        var roseCount = 0
        var wobbledCount = 0
        after2s.forEach { b ->
            val p0 = initialPositions[b.id] ?: return@forEach
            if (b.worldPosition.y > p0.y || b.age < 1.5f) roseCount++
            if (abs(b.worldPosition.x - p0.x) > 0.005f || abs(b.worldPosition.z - p0.z) > 0.005f) wobbledCount++
        }
        assertTrue("Bubbles must rise continuously ($roseCount/32)", roseCount >= 28)
        assertTrue("Bubbles must wobble laterally ($wobbledCount/32)", wobbledCount >= 24)

        // Back-to-front depth sorting in instanceData(camera) (5 floats per bubble: x,y,z,radius,opacity)
        scene.camera.update(scene.camera.config.copy(aspect = 1080f / 2340f))
        val instances = sys.instanceData(scene.camera)
        assertEquals(after2s.size * 5, instances.size)
        var prevDistSq = Float.POSITIVE_INFINITY
        for (i in 0 until after2s.size) {
            val bx = instances[i * 5]
            val by = instances[i * 5 + 1]
            val bz = instances[i * 5 + 2]
            val dx = bx - scene.camera.eyePosition.x
            val dy = by - scene.camera.eyePosition.y
            val dz = bz - scene.camera.eyePosition.z
            val d2 = dx * dx + dy * dy + dz * dz
            assertTrue("Bubble instances must be sorted back-to-front (idx=$i, d2=$d2, prev=$prevDistSq)", d2 <= prevDistSq + 1e-3f)
            prevDistSq = d2
        }

        // Long pause/resume dt clamp: jumping +60s in one step must not cause explosive single-frame vertical jump
        val beforeJump = sys.activeBubbles().associate { it.id to it.worldPosition.y }
        sys.update(t + 60f, target = 32, speedMultiplier = 1.05f)
        val maxSingleStepDeltaY = sys.activeBubbles().maxOfOrNull { b ->
            val prevY = beforeJump[b.id] ?: b.worldPosition.y
            if (b.worldPosition.y >= prevY) b.worldPosition.y - prevY else 0f
        } ?: 0f
        assertTrue("Clamped pause resume dt must prevent explosive jump (deltaY=$maxSingleStepDeltaY)", maxSingleStepDeltaY < 0.6f)
    }

    @Test
    fun `P0-01 to P0-07 shared wave field, Snell refraction, Beer-Lambert optics, and shader tokens hold`() {
        val scene = WaterScene3D()
        val wf = WaterOpticalCausality.waveFieldFromScene(scene)

        // Wave field responds smoothly across time and space
        val f0 = wf.field(0f, -10f, 0f)
        val f1 = wf.field(0f, -10f, 1.5f)
        assertNotEquals(f0, f1, 1e-4f)

        // Snell sunlight projection shifts horizontally with depth according to lightDirection
        val shallowXZ = WaterOpticalCausality.refractSunToSurfaceXZ(Vec3(0f, 1f, -10f), scene.lightDirection, scene.waveBaseY)
        val deepXZ = WaterOpticalCausality.refractSunToSurfaceXZ(Vec3(0f, -5.5f, -10f), scene.lightDirection, scene.waveBaseY)
        val shiftX = deepXZ.first - shallowXZ.first
        assertTrue("Deeper floor points must shift along sunlight origin X (shiftX=$shiftX, lightX=${scene.lightDirection.x})", abs(shiftX) > 1.0f && (shiftX * scene.lightDirection.x > 0f))

        // Beer-Lambert RGB: red attenuates faster than green/blue in clear water
        val tr = WaterOpticalCausality.transmittance(8f, scene.medium.sigmaA, scene.medium.sigmaS, scene.medium.clarity)
        assertTrue("Red (${tr[0]}) must attenuate faster than green (${tr[1]})", tr[0] < tr[1])
        assertTrue("Green (${tr[1]}) must attenuate faster than or near blue (${tr[2]})", tr[1] <= tr[2] + 0.05f)

        // Fresnel + TIR energy conservation
        val normalView = WaterOpticalCausality.underwaterInterface(cosI = 0.95f)
        assertFalse(normalView.totalInternalReflection)
        assertEquals(1f, normalView.reflectionWeight + normalView.transmissionWeight, 1e-5f)

        val grazingView = WaterOpticalCausality.underwaterInterface(cosI = 0.25f)
        assertTrue("Shallow grazing angle underwater must trigger TIR", grazingView.totalInternalReflection)
        assertEquals(1f, grazingView.reflectionWeight, 1e-5f)
        assertEquals(0f, grazingView.transmissionWeight, 1e-5f)

        // Shader sources keep physical refraction, volumetric, caustics, and 3D bubble optics
        assertTrue(GLShaderSource.SURFACE_OPTICS_FRAGMENT.contains("refract"))
        assertTrue(GLShaderSource.WORLD_CAUSTICS_FRAGMENT.contains("projectedSurfaceXZ"))
        assertTrue(GLShaderSource.VOLUMETRIC_FRAGMENT.contains("sigmaS*ingress*phase*lightTrans*viewTrans*stepLen"))
        assertTrue(GLShaderSource.BUBBLE_FRAGMENT.contains("uLightDir"))
    }

    @Test
    fun `P0-10 EvidenceZipExporterV2 emits honest tab04_dynamic_evidence json without fabricating device captures`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recorder = WaterLabTelemetryRecorder()
        val scene = WaterScene3D()
        val renderer = WaterScene3DRenderer(scene)
        val snap = EvidenceRuntimeSnapshot(
            contextGeneration = 1,
            surfaceGeneration = 1,
            frameId = 42L,
            timestampNanos = 123_456_789L,
            actualRenderer = "TAB04_GLES3_ACTIVE",
            readyStage = "TAB04_GLES3_ACTIVE",
            outputEvidenceLevel = "NONE",
            effectiveParameters = emptyMap(),
            seed = scene.sceneSeed,
            waveSeedPhase = scene.waveSeedPhase,
            sceneConfig = scene.sceneConfig(),
            opticalConfig = scene.opticalConfig(),
            cameraMatrices = emptyMap(),
            diagnostic = renderer.diagnosticSnapshot(),
            profilerSnapshot = emptyMap(),
            qualityLabel = "Q0",
            qualityTransitions = emptyList(),
            gpuCapabilities = mapOf("status" to "NOT_CAPTURED"),
            capturedPngs = emptyMap(),
            captureManifest = emptyMap(),
            staticBackgroundMode = "STATIC_BACKGROUND_DISABLED",
            staticBackgroundParticipation = "NONE_V2_EXCLUSIVE",
            v1HostMounted = false,
            independentLayerReport = renderer.independentLayerReport(),
            textureSourceReport = renderer.textureSourceReport(),
            hostInstanceId = 7001L,
            dynamicEvidence = mapOf(
                "active_bubbles" to 26,
                "depth_layers" to mapOf("FOREGROUND" to 8, "MIDGROUND" to 11, "FARGROUND" to 7),
            ),
        )

        val res = EvidenceZipExporterV2.exportImmutable(context, recorder, snap)
        ZipFile(res.zipFile).use { zip ->
            val entry = zip.getEntry("05_VISUAL_CAPTURE/tab04_dynamic_evidence.json")
            assertTrue("ZIP must include tab04_dynamic_evidence.json", entry != null)
            val json = JSONObject(zip.getInputStream(entry).bufferedReader().readText())
            assertEquals("TAB04_GLES3_ACTIVE", json.getString("actual_renderer"))
            assertEquals("PENDING_DEVICE_ACCEPTANCE", json.getString("real_device_video_status"))
            assertFalse(json.getBoolean("continuous_motion_verified_on_device"))
            assertEquals(26, json.getJSONObject("dynamic_telemetry").getInt("active_bubbles"))
        }
    }
}
