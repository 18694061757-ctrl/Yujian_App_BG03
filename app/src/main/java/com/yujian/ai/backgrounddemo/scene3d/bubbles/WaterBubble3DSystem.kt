package com.yujian.ai.backgrounddemo.scene3d.bubbles

import com.yujian.ai.backgrounddemo.scene3d.WaterCamera3D
import com.yujian.ai.backgrounddemo.scene3d.geometry.Vec3
import com.yujian.ai.backgrounddemo.scene3d.geometry.projectToNdc
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Round07 P0-01/P0-04: Explicit 3D spatial depth stratification for rising bubbles. */
enum class BubbleDepthLayer {
    FOREGROUND,
    MIDGROUND,
    FARGROUND,
}

/**
 * World-space 3D bubble particles for Water World (Round07 P0-04).
 * Each bubble owns id/worldPosition/worldVelocity/worldRadius/age/lifetime/seed/opticalParameters
 * plus real physical buoyancy, drag, depth layer, and near-surface fade-out.
 * Screen position & size come ONLY from the unified camera projection (near-large/far-small).
 * Fixed seed reproduces identical fields; center ~60% safe corridor is protected.
 */
data class WaterBubble3D(
    val id: Int,
    var worldPosition: Vec3,
    var worldVelocity: Vec3,
    var worldRadius: Float,
    var age: Float,
    var lifetime: Float,
    val seed: Long,
    var optical: BubbleOptical,
    var active: Boolean = true,
    var buoyancy: Float = 0.48f,
    var drag: Float = 1.45f,
    var depthLayer: BubbleDepthLayer = BubbleDepthLayer.MIDGROUND,
    var surfaceFade: Float = 1f,
) {
    data class BubbleOptical(
        val baseOpacity: Float,
        val specular: Float,
        val refractionTint: Float,
    )
}

class WaterBubble3DSystem(
    val maxCapacity: Int = 48,
    seed: Long = 0x4255424233444C44L, // "BUBB3DLD"
) {
    /** Real mutable scene seed — a new seed redistributes every bubble deterministically. */
    @Volatile var seed: Long = seed
        private set

    private val bubbles = MutableList(maxCapacity) { index ->
        WaterBubble3D(
            id = index,
            worldPosition = Vec3.ZERO,
            worldVelocity = Vec3.ZERO,
            worldRadius = 0.06f,
            age = 0f,
            lifetime = 12f,
            seed = seed + index,
            optical = WaterBubble3D.BubbleOptical(0f, 0f, 0f),
            active = false,
        )
    }
    private val recycleCounts = IntArray(maxCapacity)
    private var lastTime = 0f
    private var targetCount = 26

    /** Reset with deterministic RNG; distribute across foreground/midground/farground corridors. */
    fun reset(target: Int) {
        targetCount = target.coerceIn(0, maxCapacity)
        lastTime = 0f
        recycleCounts.fill(0)
        val rng = Random(seed)
        for (i in 0 until maxCapacity) {
            val b = bubbles[i]
            if (i < targetCount) {
                spawn(b, rng, stagger = i.toFloat() / targetCount.coerceAtLeast(1), layerSlot = i)
            } else {
                b.active = false
            }
        }
    }

    /** Adopt a new scene seed and deterministically redistribute every bubble. */
    fun reseed(sceneSeed: Long, target: Int) {
        seed = sceneSeed xor 0x4255424233444C44L
        reset(target)
    }

    private fun chooseLayer(layerSlot: Int): BubbleDepthLayer = when (layerSlot % 10) {
        0, 3, 7 -> BubbleDepthLayer.FOREGROUND
        1, 4, 6, 8 -> BubbleDepthLayer.MIDGROUND
        else -> BubbleDepthLayer.FARGROUND
    }

    private fun spawn(b: WaterBubble3D, rng: Random, stagger: Float, layerSlot: Int = b.id) {
        val layer = chooseLayer(layerSlot)
        val depthZ = when (layer) {
            BubbleDepthLayer.FOREGROUND -> -(2.2f + rng.nextFloat() * 4.8f)   // [-7.0, -2.2]
            BubbleDepthLayer.MIDGROUND -> -(7.2f + rng.nextFloat() * 9.0f)    // [-16.2, -7.2]
            BubbleDepthLayer.FARGROUND -> -(16.5f + rng.nextFloat() * 11.5f)  // [-28.0, -16.5]
        }
        val onLeft = rng.nextBoolean()
        // Keep ~85% of bubbles in left/right frame corridors to preserve the quiet central corridor
        // while allowing subtle depth accents near inner edges.
        val corridor = if (rng.nextFloat() < 0.86f) {
            if (onLeft) -9.2f + rng.nextFloat() * 3.4f else 5.8f + rng.nextFloat() * 3.4f
        } else {
            if (onLeft) -5.8f + rng.nextFloat() * 1.8f else 4.0f + rng.nextFloat() * 1.8f
        }
        // Larger bubbles in foreground, medium in midground, smaller delicate bubbles in farground.
        val radius = when (layer) {
            BubbleDepthLayer.FOREGROUND -> 0.13f + rng.nextFloat() * 0.11f
            BubbleDepthLayer.MIDGROUND -> 0.085f + rng.nextFloat() * 0.085f
            BubbleDepthLayer.FARGROUND -> 0.05f + rng.nextFloat() * 0.06f
        }
        // Larger bubbles experience stronger buoyancy relative to drag (physical Stokes/terminal rise).
        val drag = 1.35f + rng.nextFloat() * 0.45f
        val terminalRise = (0.24f + radius * 1.95f + rng.nextFloat() * 0.14f).coerceIn(0.24f, 0.86f)
        val buoyancy = terminalRise * drag
        val startY = -3.7f + stagger * 7.0f

        b.depthLayer = layer
        b.worldPosition = Vec3(corridor, startY, depthZ)
        b.worldVelocity = Vec3(
            (rng.nextFloat() - 0.5f) * 0.11f,
            terminalRise * (0.72f + rng.nextFloat() * 0.28f),
            (rng.nextFloat() - 0.5f) * 0.03f,
        )
        b.worldRadius = radius
        b.buoyancy = buoyancy
        b.drag = drag
        b.age = stagger * 5.5f
        b.lifetime = 10f + rng.nextFloat() * 12f
        b.optical = WaterBubble3D.BubbleOptical(
            baseOpacity = when (layer) {
                BubbleDepthLayer.FOREGROUND -> 0.62f + rng.nextFloat() * 0.30f
                BubbleDepthLayer.MIDGROUND -> 0.48f + rng.nextFloat() * 0.32f
                BubbleDepthLayer.FARGROUND -> 0.34f + rng.nextFloat() * 0.28f
            },
            specular = 0.55f + rng.nextFloat() * 0.45f,
            refractionTint = rng.nextFloat(),
        )
        b.surfaceFade = computeSurfaceFade(startY, b.age)
        b.active = true
    }

    private fun computeSurfaceFade(worldY: Float, age: Float): Float {
        val birthFade = (age / 0.45f).coerceIn(0.15f, 1f)
        val topFade = if (worldY > SURFACE_FADE_START_Y) {
            ((SURFACE_RECYCLE_Y - worldY) / (SURFACE_RECYCLE_Y - SURFACE_FADE_START_Y)).coerceIn(0f, 1f)
        } else {
            1f
        }
        return (birthFade * topFade).coerceIn(0f, 1f)
    }

    /**
     * Advance world-space 3D bubble physics with buoyancy, drag, multi-harmonic lateral wobble,
     * near-surface fade-out, deterministic recycling, and clamped delta-time (pause/resume safe).
     */
    fun update(timeSeconds: Float, target: Int, speedMultiplier: Float) {
        if (timeSeconds < lastTime) reset(target)
        val dt = (timeSeconds - lastTime).coerceIn(0f, MAX_STEP_DT_SEC)
        lastTime = timeSeconds
        targetCount = target.coerceIn(0, maxCapacity)
        val spd = speedMultiplier.coerceIn(0f, 3f)
        for (i in 0 until maxCapacity) {
            val b = bubbles[i]
            if (i >= targetCount) {
                b.active = false
                continue
            }
            if (!b.active) {
                val spawnRng = Random(seed xor ((i.toLong() + 1L) * 0x9E3779B97F4A7C15UL.toLong()))
                spawn(b, spawnRng, stagger = spawnRng.nextFloat(), layerSlot = i)
            }
            val effectiveDt = dt * spd
            b.age += effectiveDt
            if (b.age >= b.lifetime || b.worldPosition.y >= SURFACE_RECYCLE_Y) {
                recycleCounts[i]++
                val recycleSeed = seed xor ((i.toLong() + 1L) * 31_337L + recycleCounts[i].toLong() * 1_000_003L)
                spawn(b, Random(recycleSeed), stagger = 0f, layerSlot = i)
                continue
            }
            // Buoyancy + hydrodynamic drag integration along +Y.
            val accelY = b.buoyancy - b.drag * b.worldVelocity.y
            val nextVy = (b.worldVelocity.y + accelY * effectiveDt).coerceIn(0.12f, 0.95f)
            // Irregular low-frequency lateral drift & helical wobble (non-mechanical).
            val phase = ((b.seed xor seed) and 0x3FFL).toFloat() * 0.017f
            val wobbleX = sin(b.age * 1.32f + phase) * 0.075f + sin(b.age * 0.57f + phase * 1.9f) * 0.042f
            val wobbleZ = cos(b.age * 0.88f + phase * 1.3f) * 0.028f

            val nextX = (b.worldPosition.x + (b.worldVelocity.x + wobbleX) * effectiveDt).coerceIn(-11.5f, 11.5f)
            val nextY = b.worldPosition.y + nextVy * effectiveDt
            val nextZ = (b.worldPosition.z + (b.worldVelocity.z + wobbleZ) * effectiveDt).coerceIn(-29f, -1.8f)

            b.worldVelocity = Vec3(b.worldVelocity.x, nextVy, b.worldVelocity.z)
            b.worldPosition = Vec3(nextX, nextY, nextZ)
            b.surfaceFade = computeSurfaceFade(nextY, b.age)
        }
    }

    fun activeBubbles(): List<WaterBubble3D> = bubbles.filter { it.active }

    fun depthLayerDistribution(): Map<BubbleDepthLayer, Int> {
        val counts = linkedMapOf(
            BubbleDepthLayer.FOREGROUND to 0,
            BubbleDepthLayer.MIDGROUND to 0,
            BubbleDepthLayer.FARGROUND to 0,
        )
        bubbles.forEach { b ->
            if (b.active) counts[b.depthLayer] = (counts[b.depthLayer] ?: 0) + 1
        }
        return counts
    }

    fun trajectorySample(limit: Int = 8): List<Map<String, Any>> =
        activeBubbles().take(limit).map { b ->
            mapOf(
                "id" to b.id,
                "layer" to b.depthLayer.name,
                "x" to b.worldPosition.x,
                "y" to b.worldPosition.y,
                "z" to b.worldPosition.z,
                "vy" to b.worldVelocity.y,
                "radius" to b.worldRadius,
                "age" to b.age,
                "surface_fade" to b.surfaceFade,
            )
        }

    /** Project a bubble to screen: pixel radius from camera distance (near-large/far-small). */
    fun projectBubble(
        b: WaterBubble3D,
        camera: WaterCamera3D,
        widthPx: Float,
        heightPx: Float,
    ): BubbleProjection? {
        val ndc = projectToNdc(camera.viewProjection, b.worldPosition)
        if (ndc.z !in -1f..1f) return null
        val edgeWorld = b.worldPosition + Vec3(b.worldRadius, 0f, 0f)
        val edgeNdc = projectToNdc(camera.viewProjection, edgeWorld)
        val radiusPx = (kotlin.math.abs(edgeNdc.x - ndc.x) * 0.5f * widthPx).coerceAtLeast(0.5f)
        val distance = (camera.eyePosition - b.worldPosition).length()
        val fade = exp(-distance * DISTANCE_ATTENUATION_K).coerceIn(0f, 1f)
        return BubbleProjection(
            xPx = (ndc.x + 1f) * 0.5f * widthPx,
            yPx = (1f - ndc.y) * 0.5f * heightPx,
            radiusPx = radiusPx,
            distance = distance,
            opacity = (b.optical.baseOpacity * fade * b.surfaceFade).coerceIn(0f, 1f),
        )
    }

    /**
     * Pack bubble instance data (x,y,z,radius,opacity) sorted back-to-front by camera distance
     * so transparent glass bubbles composite cleanly without alpha-order artifacts.
     * Distance attenuation & near-surface fade-out are folded once into GPU opacity.
     */
    fun instanceData(camera: WaterCamera3D): FloatArray {
        val active = activeBubbles().sortedByDescending { b ->
            val dx = camera.eyePosition.x - b.worldPosition.x
            val dy = camera.eyePosition.y - b.worldPosition.y
            val dz = camera.eyePosition.z - b.worldPosition.z
            dx * dx + dy * dy + dz * dz
        }
        val data = FloatArray(active.size * 5)
        active.forEachIndexed { i, b ->
            val distance = (camera.eyePosition - b.worldPosition).length()
            val farFade = exp(-distance * DISTANCE_ATTENUATION_K).coerceIn(0f, 1f)
            data[i * 5] = b.worldPosition.x
            data[i * 5 + 1] = b.worldPosition.y
            data[i * 5 + 2] = b.worldPosition.z
            data[i * 5 + 3] = b.worldRadius
            data[i * 5 + 4] = (b.optical.baseOpacity * farFade * b.surfaceFade).coerceIn(0f, 1f)
        }
        return data
    }

    /** No-camera overload for JVM tests / callers that only need geometry. */
    fun instanceData(): FloatArray = FloatArray(activeBubbles().size * 5).also { data ->
        activeBubbles().forEachIndexed { i, b ->
            data[i * 5] = b.worldPosition.x
            data[i * 5 + 1] = b.worldPosition.y
            data[i * 5 + 2] = b.worldPosition.z
            data[i * 5 + 3] = b.worldRadius
            data[i * 5 + 4] = (b.optical.baseOpacity * b.surfaceFade).coerceIn(0f, 1f)
        }
    }

    data class BubbleProjection(
        val xPx: Float,
        val yPx: Float,
        val radiusPx: Float,
        val distance: Float,
        val opacity: Float,
    )

    companion object {
        const val MAX_STEP_DT_SEC = 0.1f
        const val SURFACE_FADE_START_Y = 3.05f
        const val SURFACE_RECYCLE_Y = 3.98f
        const val DISTANCE_ATTENUATION_K = 0.016f
    }
}
