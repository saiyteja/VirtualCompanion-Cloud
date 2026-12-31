package com.example.virtualcompanion.renderer

import android.content.Context
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.SwapChainFlags
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.Animator
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.MaterialProvider
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

class FilamentRenderer(
    private val context: Context,
    private val textureView: TextureView,
    private val modelFileName: String = "character.glb",
    private val defaultAnimationName: String = "idle",
    private val normalViewportHeightRatio: Float = 1.0f,
    private val keepMouthClosedByDefault: Boolean = false,
    private val clipBlendSec: Float = 0f,
    /** Gives a joint its share of the blend time (0 = change at once). Set = changes of clip run out softly, see [InertialPose]. */
    private val jointBlend: ((String) -> Float)? = null
) {
    private val choreographer = Choreographer.getInstance()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var loggedFirstFrame = false

    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val view: View
    private val camera: Camera
    private var swapChain: SwapChain? = null
    private val uiHelper: UiHelper

    private val materialProvider: MaterialProvider
    private val assetLoader: AssetLoader
    private val resourceLoader: ResourceLoader
    private var asset: FilamentAsset? = null
    private var animator: Animator? = null

    // Primary body animation playback state
    private var activeAnimIndex: Int = -1
    private var activeAnimName: String = ""
    private var activeAnimDurationSec: Float = 0f
    private var activeAnimLoop: Boolean = true
    private var animStartTimeNanos: Long = 0L

    // Previous body clip, faded out over clipBlendSec after a change of clip
    private var previousAnimIndex: Int = -1
    private var previousAnimTimeSec: Float = 0f
    private var activeAnimTimeSec: Float = 0f
    private var activeBlendSec: Float = clipBlendSec

    /** Called at the start of every drawn frame, before the pose is set, with the time since the last one. */
    var onFrame: ((dtSec: Float) -> Unit)? = null

    /** Seconds since the start of the body clip, given from outside. NaN = the renderer counts by itself. */
    var clipTimeSec: Float = Float.NaN

    /** Upper limit for drawn frames per second; 0 = every frame of the screen. */
    var maxFps: Int = 0
    private var lastDrawnNanos = 0L

    private var joints = IntArray(0)
    private var jointShare = FloatArray(0)
    private var faceShare = FloatArray(0)
    private var inertia: InertialPose? = null
    private var pose = FloatArray(0)
    private var poseSoon = FloatArray(0)
    private var bodyChanged = false
    private var faceChanged = false
    private val jointMatrix = FloatArray(16)
    private val viewMatrix = DoubleArray(16)
    private val projectionMatrix = DoubleArray(16)
    private var leanName = ""
    private var leanRoll = 0f
    private var leanPitch = 0f
    private var tweaks: List<JointTweak> = emptyList()
    private var tweakShare = 0f

    /** Name of the body clip that is playing now. */
    val currentClipName: String
        get() = activeAnimName

    // Secondary layered mouth/viseme clip (only animates mouth bones + weights)
    private var activeMouthClipIndex: Int = -1
    private var activeMouthClipName: String = ""
    private var activeMouthClipDurationSec: Float = 0f
    private var mouthClipStartTimeNanos: Long = 0L
    private var clearMouthClipRunnable: Runnable? = null

    // Morph target state (Filament 1.56.0 RenderableManager.setMorphWeights)
    private var morphTargetEntity: Int = 0
    private var morphTargetCount: Int = 0
    private var morphOverrideWeights: FloatArray = FloatArray(0)
    private var morphUploadBuffer: FloatArray = FloatArray(0)
    private var hasActiveMorphOverride: Boolean = false
    private var clearMorphRunnable: Runnable? = null

    // Procedural Walk & Climb state (rest-pose based, non-accumulating)
    private var lastFrameTimeNanos: Long = 0L
    private var isWalking: Boolean = false
    private var walkBlend: Float = 0f
    private var walkPhaseRad: Float = 0f
    private var isClimbing: Boolean = false
    private var climbBlend: Float = 0f
    private var climbPhaseRad: Float = 0f
    private val boneRestMatrices = mutableMapOf<String, FloatArray>()
    private val boneEntities = mutableMapOf<String, Int>()
    private val tempBoneMatrix = FloatArray(16)

    // Spine entity is layered AFTER Gentle_Idle applies (never overwritten with rest matrix)
    private var spineEntity: Int = 0
    private val spineAnimatedMatrix = FloatArray(16)

    // Camera zoom
    private val clampedHeightRatio: Float = normalViewportHeightRatio.coerceIn(0.4f, 1.5f)
    private val normalCameraDistanceMultiplier: Float =
        DEFAULT_CAMERA_DISTANCE_MULTIPLIER * clampedHeightRatio
    private val attackCameraDistanceMultiplier: Float =
        ATTACK_CAMERA_DISTANCE_MULTIPLIER * clampedHeightRatio
    private val playCameraDistanceMultiplier: Float =
        PLAY_CAMERA_DISTANCE_MULTIPLIER * clampedHeightRatio

    private var modelMaxHalfExtent: Float = 0.1f
    private var currentCameraDistanceMultiplier: Float = normalCameraDistanceMultiplier
    private var targetCameraDistanceMultiplier: Float = normalCameraDistanceMultiplier
    private var isAttackZoomActive: Boolean = false
    private var isAttackPlaying: Boolean = false
    private var isPlayZoomActive: Boolean = false

    // Orientation
    private var currentYaw = 0f
    private var targetYaw = 0f
    private var currentPitch = 0f
    private var targetPitch = 0f
    private var modelCenter = floatArrayOf(0f, 0f, 0f)
    private val transformMatrix = FloatArray(16)

    private val lightEntities = mutableListOf<Int>()
    private var indirectLight: IndirectLight? = null

    companion object {
        private const val TAG = "FilamentRenderer"
        private const val NEAR_PLANE = 0.1
        private const val FAR_PLANE = 2000.0
        private const val DEFAULT_CAMERA_DISTANCE_MULTIPLIER = 2.8f
        private const val PLAY_CAMERA_DISTANCE_MULTIPLIER = 3.5f
        private const val ATTACK_CAMERA_DISTANCE_MULTIPLIER = 4.5f
        private const val CAMERA_ZOOM_SMOOTHING = 0.12f

        // Orange Creature v12 mouth morph target indices
        private const val MORPH_MOUTH_CLOSE = 10
        private const val MORPH_MOUTH_SEAL_CORRECTIVE = 11
        private const val MORPH_MOUTH_OPEN_ORIGINAL = 12

        // Smooth blend rate (~0.2s transition)
        private const val PROCEDURAL_BLEND_SPEED_PER_SEC = 5.0f

        // Procedural Walk Cycle tuning (preserved exactly from working milestone)
        private const val WALK_CYCLE_RAD_PER_SEC = 7.2f
        private const val WALK_LEG_SWING_DEG = 26f
        private const val WALK_KNEE_BEND_DEG = 28f
        private const val WALK_FOOT_PITCH_DEG = 14f
        private const val WALK_ARM_SWING_DEG = 22f
        private const val WALK_FOREARM_BEND_DEG = 16f
        private const val WALK_HIP_BOB_UNITS = 0.045f
        private const val WALK_HIP_SWAY_DEG = 3.5f
        private const val WALK_HIP_LEAN_DEG = 3.0f
        private const val WALK_TAIL_WAG_DEG = 12f

        // Procedural Climb Cycle tuning (layered spine + improved posture)
        private const val CLIMB_CYCLE_RAD_PER_SEC = 6.4f
        private const val CLIMB_SPINE_LEAN_DEG = 12.0f       // Conservative forward lean toward wall
        private const val CLIMB_SPINE_TWIST_DEG = 8.0f       // Subtle torso twist toward reaching arm
        private const val CLIMB_SPINE_SWAY_DEG = 4.0f        // Subtle lateral bend
        private const val CLIMB_ARM_BASE_RAISE_DEG = 28f     // Keeps hands raised toward the wall
        private const val CLIMB_ARM_REACH_SWING_DEG = 36f    // Alternating reach-up vs pull-down
        private const val CLIMB_FOREARM_PULL_DEG = 36f       // Clear elbow bend on pull phase
        private const val CLIMB_LEG_BASE_LIFT_DEG = 16f      // Biases knees forward toward wall
        private const val CLIMB_LEG_STEP_DEG = 30f           // Alternating step drive
        private const val CLIMB_KNEE_BEND_DEG = 50f          // Visible knee bend on foot lift
        private const val CLIMB_FOOT_PITCH_DEG = 22f         // Ankle flex while stepping
        private const val CLIMB_HIP_SURGE_UNITS = 0.048f     // Subtle upward pull surge
        private const val CLIMB_HIP_SHIFT_X_UNITS = 0.042f   // Weight transfer toward pulling arm
        private const val CLIMB_HIP_SWAY_DEG = 5.5f          // Torso roll with weight transfer
        private const val CLIMB_HIP_LEAN_DEG = 6.0f          // Slight hip lean into the screen edge
        private const val CLIMB_TAIL_SWAY_DEG = 10f

        private val PROCEDURAL_BONE_NAMES = listOf(
            "hips",
            "thigh.L", "shin.L", "paw_foot.L",
            "thigh.R", "shin.R", "paw_foot.R",
            "upper_arm.L", "forearm.L",
            "upper_arm.R", "forearm.R",
            "tail_01", "tail_02"
        )

        init {
            Utils.init()
        }
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isRunning) return
            choreographer.postFrameCallback(this)

            try {
                if (uiHelper.isReadyToRender && isFrameDue(frameTimeNanos)) {
                    if (!loggedFirstFrame) {
                        loggedFirstFrame = true
                        Log.d(TAG, "[DIAG] ($modelFileName) First frame ready (swapChain=${swapChain != null})")
                    }
                    onFrame?.let {
                        val dt = if (lastFrameTimeNanos == 0L) 0.016f
                        else ((frameTimeNanos - lastFrameTimeNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                        it(dt)
                    }
                    updateSkeletalAnimation(frameTimeNanos)
                    updateCharacterOrientation()
                    updateCameraZoom()
                    swapChain?.let { chain ->
                        if (renderer.beginFrame(chain, frameTimeNanos)) {
                            renderer.render(view)
                            renderer.endFrame()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "[DIAG] ($modelFileName) Rendering exception in doFrame", e)
            }
        }
    }

    init {
        textureView.isOpaque = false

        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView()

        val cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)

        scene.skybox = null
        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT

        renderer.clearOptions = renderer.clearOptions.apply {
            clear = true
            clearColor = floatArrayOf(0f, 0f, 0f, 0f)
        }

        setupBalancedLighting()

        materialProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine)

        uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
            isOpaque = false
            renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    swapChain?.let { engine.destroySwapChain(it) }
                    swapChain = engine.createSwapChain(surface, SwapChainFlags.CONFIG_TRANSPARENT)
                }

                override fun onDetachedFromSurface() {
                    swapChain?.let {
                        engine.destroySwapChain(it)
                        engine.flushAndWait()
                    }
                    swapChain = null
                }

                override fun onResized(width: Int, height: Int) {
                    view.viewport = Viewport(0, 0, width, height)
                    val aspect = width.toDouble() / height.toDouble().coerceAtLeast(1.0)
                    camera.setProjection(45.0, aspect, NEAR_PLANE, FAR_PLANE, Camera.Fov.VERTICAL)
                }
            }
        }
        uiHelper.attachTo(textureView)

        loadGlbFromAssets(modelFileName)
    }

    private fun isFrameDue(now: Long): Boolean {
        // a quarter of a frame early is fine, so that 60 on a 60 Hz screen never drops one
        if (maxFps > 0 && now - lastDrawnNanos < 750_000_000L / maxFps) return false
        lastDrawnNanos = now
        return true
    }

    fun isAttackAnimationActive(): Boolean = isAttackPlaying

    /** Shows or hides a node that no clip moves. */
    fun setNodeVisible(name: String, visible: Boolean) = setNodeSize(name, if (visible) 1f else 0f)

    /** Changes the size of a node that no clip moves; 1 is its own size, 0 hides it. */
    fun setNodeSize(name: String, share: Float) {
        val tm = engine.transformManager
        val instance = tm.getInstance(asset?.getFirstEntityByName(name) ?: 0)
        if (instance == 0) return
        tm.getTransform(instance, jointMatrix)
        val size = share.coerceAtLeast(1e-4f)
        for (column in 0..2) for (row in 0..2) jointMatrix[column * 4 + row] = if (row == column) size else 0f
        tm.setTransform(instance, jointMatrix)
    }

    /** Where a node is seen in the view: x from the left and y from the top, each as a share of the view, or null. */
    fun placeOf(name: String): FloatArray? {
        val tm = engine.transformManager
        val instance = tm.getInstance(asset?.getFirstEntityByName(name) ?: 0)
        if (instance == 0) return null
        tm.getWorldTransform(instance, jointMatrix)
        camera.getViewMatrix(viewMatrix)
        camera.getProjectionMatrix(projectionMatrix)
        val point = doubleArrayOf(jointMatrix[12].toDouble(), jointMatrix[13].toDouble(), jointMatrix[14].toDouble(), 1.0)
        val seen = DoubleArray(4) { row -> (0..3).sumOf { viewMatrix[it * 4 + row] * point[it] } }
        val clip = DoubleArray(4) { row -> (0..3).sumOf { projectionMatrix[it * 4 + row] * seen[it] } }
        if (clip[3] <= 0.0) return null
        return floatArrayOf((0.5 + 0.5 * clip[0] / clip[3]).toFloat(), (0.5 - 0.5 * clip[1] / clip[3]).toFloat())
    }

    /** Tilts a joint on top of the clip: [roll] to the right as seen by the viewer, [pitch] backwards, in degrees. */
    fun lean(name: String, roll: Float, pitch: Float) {
        leanName = name
        leanRoll = roll
        leanPitch = pitch
    }

    /** A small change of a joint on top of the clip: its height as a share, how far it moves down, and a turn to the left in degrees. */
    class JointTweak(val name: String, val height: Float = 1f, val down: Float = 0f, val turn: Float = 0f)

    /** Uses this [share] of the changes from now on: 0 = none, 1 = all of it. */
    fun tweak(all: List<JointTweak>, share: Float) {
        tweaks = all
        tweakShare = share
    }

    private fun applyTweaks() {
        if (tweakShare < 0.005f) return
        val tm = engine.transformManager
        for (t in tweaks) {
            val instance = tm.getInstance(asset?.getFirstEntityByName(t.name) ?: 0)
            if (instance == 0) continue
            // like the lean it never adds up
            tm.getTransform(instance, jointMatrix)
            jointMatrix[13] -= t.down * tweakShare
            if (t.turn != 0f) Matrix.rotateM(jointMatrix, 0, t.turn * tweakShare, 0f, 0f, 1f)
            Matrix.scaleM(jointMatrix, 0, 1f, 1f + (t.height - 1f) * tweakShare, 1f)
            tm.setTransform(instance, jointMatrix)
        }
    }

    private fun applyLean() {
        if (abs(leanRoll) < 0.05f && abs(leanPitch) < 0.05f) return
        val tm = engine.transformManager
        val instance = tm.getInstance(asset?.getFirstEntityByName(leanName) ?: 0)
        if (instance == 0) return
        // every clip sets the joint anew for the next picture, so this never adds up
        tm.getTransform(instance, jointMatrix)
        Matrix.rotateM(jointMatrix, 0, -leanRoll, 0f, 0f, 1f)
        Matrix.rotateM(jointMatrix, 0, -leanPitch, 1f, 0f, 0f)
        tm.setTransform(instance, jointMatrix)
    }

    private fun prepareInertia(loadedAsset: FilamentAsset) {
        val share = jointBlend ?: return
        val all = loadedAsset.instance?.takeIf { it.skinCount > 0 }?.getJointsAt(0) ?: return
        joints = all.filter { share(loadedAsset.getName(it) ?: "") > 0f }.toIntArray()
        jointShare = FloatArray(joints.size) { share(loadedAsset.getName(joints[it]) ?: "") }
        // joints with a small share are the face; it also changes when a face is laid over the clip
        faceShare = FloatArray(joints.size) { if (jointShare[it] < 1f) jointShare[it] else -1f }
        pose = FloatArray(joints.size * InertialPose.STRIDE)
        poseSoon = FloatArray(joints.size * InertialPose.STRIDE)
        inertia = InertialPose(joints.size)
    }

    private fun readPose(into: FloatArray) {
        val tm = engine.transformManager
        for (i in joints.indices) {
            tm.getTransform(tm.getInstance(joints[i]), jointMatrix)
            PoseMath.read(jointMatrix, into, i * InertialPose.STRIDE)
        }
    }

    private fun applyInertia(anim: Animator, bodySec: Float, faceSec: Float, dtSec: Float) {
        val soft = inertia ?: return
        if (bodyChanged || faceChanged) {
            val step = 1f / 60f
            anim.applyAnimation(activeAnimIndex, (bodySec + step).coerceAtMost((activeAnimDurationSec - 0.001f).coerceAtLeast(0f)))
            if (activeMouthClipIndex >= 0) anim.applyAnimation(activeMouthClipIndex, faceSec)
            readPose(poseSoon)
            anim.applyAnimation(activeAnimIndex, bodySec)
            if (activeMouthClipIndex >= 0) anim.applyAnimation(activeMouthClipIndex, faceSec)
            readPose(pose)
            val whole = bodyChanged
            soft.change(pose, poseSoon, step) { if (whole) jointShare[it] * activeBlendSec else faceShare[it] * clipBlendSec }
            bodyChanged = false
            faceChanged = false
        } else {
            readPose(pose)
        }
        soft.apply(pose, dtSec)
        if (!soft.isActive) return
        val tm = engine.transformManager
        tm.openLocalTransformTransaction()
        for (i in joints.indices) {
            PoseMath.write(pose, i * InertialPose.STRIDE, jointMatrix)
            tm.setTransform(tm.getInstance(joints[i]), jointMatrix)
        }
        tm.commitLocalTransformTransaction()
    }
    fun getMorphTargetCount(): Int = morphTargetCount

    fun hasAnimationClip(name: String): Boolean {
        val anim = animator ?: return false
        for (i in 0 until anim.animationCount) {
            if (anim.getAnimationName(i) == name) return true
        }
        return false
    }

    fun setPlayCameraZoom(active: Boolean) {
        isPlayZoomActive = active
        updateTargetCameraDistance()
    }

    fun setWalking(walking: Boolean) {
        isWalking = walking
    }

    fun setClimbing(climbing: Boolean) {
        isClimbing = climbing
    }

    private fun updateTargetCameraDistance() {
        targetCameraDistanceMultiplier = when {
            isAttackZoomActive -> attackCameraDistanceMultiplier
            isPlayZoomActive -> playCameraDistanceMultiplier
            else -> normalCameraDistanceMultiplier
        }
    }

    fun playAnimation(name: String, loop: Boolean = true, blendSec: Float = clipBlendSec, restart: Boolean = false): Boolean {
        val anim = animator ?: return false
        val foundIndex = (0 until anim.animationCount).firstOrNull { anim.getAnimationName(it) == name } ?: -1
        if (foundIndex == -1) {
            Log.w(TAG, "[DIAG] ($modelFileName) Clip not found: '$name'")
            return false
        }
        if (!restart && foundIndex == activeAnimIndex && loop && activeAnimLoop) return true
        activeBlendSec = blendSec
        bodyChanged = true
        previousAnimIndex = if (blendSec > 0f && inertia == null) activeAnimIndex else -1
        previousAnimTimeSec = activeAnimTimeSec
        activeAnimIndex = foundIndex
        activeAnimName = name
        activeAnimDurationSec = anim.getAnimationDuration(foundIndex).coerceAtLeast(0f)
        activeAnimLoop = loop
        animStartTimeNanos = 0L

        isAttackPlaying = (name == "attack")
        isAttackZoomActive = isAttackPlaying
        updateTargetCameraDistance()

        Log.d(TAG, "[DIAG] ($modelFileName) Playing body clip '$name' (duration=${activeAnimDurationSec}s, loop=$loop)")
        return true
    }

    fun playMouthClip(name: String, durationMs: Long = 1800L): Boolean {
        val anim = animator ?: return false
        val foundIndex = (0 until anim.animationCount).firstOrNull { anim.getAnimationName(it) == name } ?: -1
        if (foundIndex == -1) {
            Log.w(TAG, "[DIAG] ($modelFileName) Mouth clip not found: '$name'")
            return false
        }

        clearMouthClipRunnable?.let { mainHandler.removeCallbacks(it) }
        activeMouthClipIndex = foundIndex
        activeMouthClipName = name
        activeMouthClipDurationSec = anim.getAnimationDuration(foundIndex).coerceAtLeast(0f)
        mouthClipStartTimeNanos = 0L
        faceChanged = true

        val runnable = Runnable { clearMouthClip() }
        clearMouthClipRunnable = runnable
        mainHandler.postDelayed(runnable, durationMs)

        Log.d(TAG, "[DIAG] ($modelFileName) Layered mouth clip '$name' for ${durationMs}ms")
        return true
    }

    fun clearMouthClip() {
        clearMouthClipRunnable?.let { mainHandler.removeCallbacks(it) }
        clearMouthClipRunnable = null
        if (activeMouthClipIndex >= 0) faceChanged = true
        activeMouthClipIndex = -1
        activeMouthClipName = ""
        activeMouthClipDurationSec = 0f
        mouthClipStartTimeNanos = 0L
    }

    fun triggerMorphExpression(
        overrides: Map<Int, Float>,
        durationMs: Long = 1800L
    ): Boolean {
        if (morphTargetEntity == 0 || morphTargetCount <= 0) return false

        clearMorphRunnable?.let { mainHandler.removeCallbacks(it) }
        clearMorphRunnable = null

        morphOverrideWeights.fill(Float.NaN)
        var appliedAny = false
        overrides.forEach { (index, weight) ->
            if (index in 0 until morphTargetCount) {
                morphOverrideWeights[index] = weight.coerceIn(0f, 1f)
                appliedAny = true
            }
        }
        hasActiveMorphOverride = appliedAny

        if (appliedAny) {
            val runnable = Runnable { clearMorphOverrides() }
            clearMorphRunnable = runnable
            mainHandler.postDelayed(runnable, durationMs)
        }
        return appliedAny
    }

    fun clearMorphOverrides() {
        clearMorphRunnable?.let { mainHandler.removeCallbacks(it) }
        clearMorphRunnable = null
        if (morphOverrideWeights.isNotEmpty()) {
            morphOverrideWeights.fill(Float.NaN)
        }
        hasActiveMorphOverride = false
    }

    private fun applyMorphWeights() {
        if (morphTargetEntity == 0 || morphTargetCount <= 0) return
        val rm = engine.renderableManager
        val ri = rm.getInstance(morphTargetEntity)
        if (ri == 0) return

        val shouldForceClosedMouth = keepMouthClosedByDefault &&
                activeMouthClipIndex == -1 &&
                morphTargetCount > MORPH_MOUTH_OPEN_ORIGINAL &&
                morphOverrideWeights[MORPH_MOUTH_OPEN_ORIGINAL].isNaN()

        if (!hasActiveMorphOverride && !shouldForceClosedMouth) return

        for (i in 0 until morphTargetCount) {
            val overrideVal = morphOverrideWeights[i]
            morphUploadBuffer[i] = when {
                !overrideVal.isNaN() -> overrideVal
                shouldForceClosedMouth && i == MORPH_MOUTH_CLOSE -> 1.0f
                shouldForceClosedMouth && i == MORPH_MOUTH_SEAL_CORRECTIVE -> 1.0f
                shouldForceClosedMouth && i == MORPH_MOUTH_OPEN_ORIGINAL -> 0.0f
                else -> 0.0f
            }
        }
        rm.setMorphWeights(ri, morphUploadBuffer, 0)
    }

    private fun captureProceduralBoneRestPoses(loadedAsset: FilamentAsset) {
        boneRestMatrices.clear()
        boneEntities.clear()
        val tm = engine.transformManager

        for (boneName in PROCEDURAL_BONE_NAMES) {
            val entity = loadedAsset.getFirstEntityByName(boneName)
            if (entity == 0) continue
            val instance = tm.getInstance(entity)
            if (instance == 0) continue

            val rest = FloatArray(16)
            tm.getTransform(instance, rest)
            boneEntities[boneName] = entity
            boneRestMatrices[boneName] = rest
        }

        // Cache spine entity separately so we always layer over its live Gentle_Idle transform
        spineEntity = loadedAsset.getFirstEntityByName("spine")
        Log.d(
            TAG,
            "[DIAG] ($modelFileName) Captured rest poses for ${boneEntities.size}/${PROCEDURAL_BONE_NAMES.size} " +
                    "procedural bones (spineEntity=$spineEntity)"
        )
    }

    private fun applyBoneOffsetFromRest(
        name: String,
        tx: Float = 0f,
        ty: Float = 0f,
        tz: Float = 0f,
        rxDeg: Float = 0f,
        ryDeg: Float = 0f,
        rzDeg: Float = 0f
    ) {
        val entity = boneEntities[name] ?: return
        val rest = boneRestMatrices[name] ?: return
        val tm = engine.transformManager
        val instance = tm.getInstance(entity)
        if (instance == 0) return

        System.arraycopy(rest, 0, tempBoneMatrix, 0, 16)
        if (tx != 0f || ty != 0f || tz != 0f) {
            Matrix.translateM(tempBoneMatrix, 0, tx, ty, tz)
        }
        if (rxDeg != 0f) Matrix.rotateM(tempBoneMatrix, 0, rxDeg, 1f, 0f, 0f)
        if (ryDeg != 0f) Matrix.rotateM(tempBoneMatrix, 0, ryDeg, 0f, 1f, 0f)
        if (rzDeg != 0f) Matrix.rotateM(tempBoneMatrix, 0, rzDeg, 0f, 0f, 1f)
        tm.setTransform(instance, tempBoneMatrix)
    }

    /**
     * Layers climbing posture offsets ON TOP of the spine's live animated Gentle_Idle transform.
     * Only active when climbBlend > 0f; never modifies the spine during Idle or WalkHorizontal.
     */
    private fun applyClimbingSpineLayer(cs: Float, cb: Float) {
        if (cb <= 0f || spineEntity == 0) return
        val tm = engine.transformManager
        val instance = tm.getInstance(spineEntity)
        if (instance == 0) return

        // Capture current animated local transform produced by animator.applyAnimation()
        tm.getTransform(instance, spineAnimatedMatrix)

        // Apply conservative climbing lean, torso twist, and lateral bend on top of live transform
        val leanDeg = CLIMB_SPINE_LEAN_DEG * cb
        val twistDeg = cs * CLIMB_SPINE_TWIST_DEG * cb
        val lateralDeg = cs * CLIMB_SPINE_SWAY_DEG * cb

        Matrix.rotateM(spineAnimatedMatrix, 0, leanDeg, 1f, 0f, 0f)
        Matrix.rotateM(spineAnimatedMatrix, 0, twistDeg, 0f, 1f, 0f)
        Matrix.rotateM(spineAnimatedMatrix, 0, lateralDeg, 0f, 0f, 1f)
        tm.setTransform(instance, spineAnimatedMatrix)
    }

    /**
     * Smoothly blends WalkHorizontal and ClimbVertical procedural cycles from saved rest poses,
     * while layering climbing spine posture directly on top of Gentle_Idle.
     */
    private fun applyProceduralMotion(dtSec: Float) {
        if (boneEntities.isEmpty()) return

        val walkTarget = if (isWalking) 1f else 0f
        val climbTarget = if (isClimbing) 1f else 0f

        val deltaBlend = PROCEDURAL_BLEND_SPEED_PER_SEC * dtSec
        walkBlend = if (walkTarget > walkBlend) {
            (walkBlend + deltaBlend).coerceAtMost(1f)
        } else {
            (walkBlend - deltaBlend).coerceAtLeast(0f)
        }
        climbBlend = if (climbTarget > climbBlend) {
            (climbBlend + deltaBlend).coerceAtMost(1f)
        } else {
            (climbBlend - deltaBlend).coerceAtLeast(0f)
        }

        if (walkBlend <= 0f && climbBlend <= 0f) return

        if (walkBlend > 0f) {
            walkPhaseRad = (walkPhaseRad + WALK_CYCLE_RAD_PER_SEC * dtSec) % (2f * Math.PI.toFloat())
        }
        if (climbBlend > 0f) {
            climbPhaseRad = (climbPhaseRad + CLIMB_CYCLE_RAD_PER_SEC * dtSec) % (2f * Math.PI.toFloat())
        }

        // --- Walk cycle factors (preserved exactly) ---
        val wb = walkBlend
        val ws = sin(walkPhaseRad)
        val wc = sin(walkPhaseRad + Math.PI.toFloat() * 0.5f)
        val wLiftL = max(0f, -ws)
        val wLiftR = max(0f, ws)
        val wBounce = abs(ws)

        // --- Climb cycle factors (alternating left/right) ---
        val cb = climbBlend
        val cs = sin(climbPhaseRad)
        val cc = sin(climbPhaseRad + Math.PI.toFloat() * 0.5f)
        val cPullL = max(0f, -cs)
        val cPullR = max(0f, cs)
        val cLegLiftL = max(0f, -cs)
        val cLegLiftR = max(0f, cs)
        val cSurge = abs(cs)

        // Spine: ONLY layered during climbing (preserves Gentle_Idle breathing and WalkHorizontal)
        applyClimbingSpineLayer(cs, cb)

        // Body (hips): weight transfer + upward pull surge while climbing
        applyBoneOffsetFromRest(
            "hips",
            tx = (cs * CLIMB_HIP_SHIFT_X_UNITS * cb),
            ty = (wBounce * WALK_HIP_BOB_UNITS * wb) + (cSurge * CLIMB_HIP_SURGE_UNITS * cb),
            rxDeg = (WALK_HIP_LEAN_DEG * wb) + (CLIMB_HIP_LEAN_DEG * cb),
            rzDeg = (ws * WALK_HIP_SWAY_DEG * wb) + (cs * CLIMB_HIP_SWAY_DEG * cb)
        )

        // Legs: working walk preserved; climb adds forward wall bias + visible knee bend
        applyBoneOffsetFromRest(
            "thigh.L",
            rxDeg = (ws * WALK_LEG_SWING_DEG * wb) +
                    ((CLIMB_LEG_BASE_LIFT_DEG + cLegLiftL * CLIMB_LEG_STEP_DEG) * cb)
        )
        applyBoneOffsetFromRest(
            "shin.L",
            rxDeg = (-wLiftL * WALK_KNEE_BEND_DEG * wb) +
                    (-cLegLiftL * CLIMB_KNEE_BEND_DEG * cb)
        )
        applyBoneOffsetFromRest(
            "paw_foot.L",
            rxDeg = ((wLiftL * WALK_FOOT_PITCH_DEG - max(0f, ws) * WALK_FOOT_PITCH_DEG * 0.4f) * wb) +
                    (cLegLiftL * CLIMB_FOOT_PITCH_DEG * cb)
        )

        applyBoneOffsetFromRest(
            "thigh.R",
            rxDeg = (-ws * WALK_LEG_SWING_DEG * wb) +
                    ((CLIMB_LEG_BASE_LIFT_DEG + cLegLiftR * CLIMB_LEG_STEP_DEG) * cb)
        )
        applyBoneOffsetFromRest(
            "shin.R",
            rxDeg = (-wLiftR * WALK_KNEE_BEND_DEG * wb) +
                    (-cLegLiftR * CLIMB_KNEE_BEND_DEG * cb)
        )
        applyBoneOffsetFromRest(
            "paw_foot.R",
            rxDeg = ((wLiftR * WALK_FOOT_PITCH_DEG - max(0f, -ws) * WALK_FOOT_PITCH_DEG * 0.4f) * wb) +
                    (cLegLiftR * CLIMB_FOOT_PITCH_DEG * cb)
        )

        // Arms: mirrored local Z-axis (rzDeg) swings forward/upward close to the wall
        applyBoneOffsetFromRest(
            "upper_arm.L",
            rzDeg = (-ws * WALK_ARM_SWING_DEG * wb) +
                    ((-CLIMB_ARM_BASE_RAISE_DEG - cs * CLIMB_ARM_REACH_SWING_DEG) * cb)
        )
        applyBoneOffsetFromRest(
            "forearm.L",
            rzDeg = (max(0f, -ws) * WALK_FOREARM_BEND_DEG * wb) +
                    (cPullL * CLIMB_FOREARM_PULL_DEG * cb)
        )

        applyBoneOffsetFromRest(
            "upper_arm.R",
            rzDeg = (-ws * WALK_ARM_SWING_DEG * wb) +
                    ((CLIMB_ARM_BASE_RAISE_DEG - cs * CLIMB_ARM_REACH_SWING_DEG) * cb)
        )
        applyBoneOffsetFromRest(
            "forearm.R",
            rzDeg = (-max(0f, ws) * WALK_FOREARM_BEND_DEG * wb) +
                    (-cPullR * CLIMB_FOREARM_PULL_DEG * cb)
        )

        // Subtle tail balance sway
        applyBoneOffsetFromRest(
            "tail_01",
            ryDeg = (ws * WALK_TAIL_WAG_DEG * wb) + (cs * CLIMB_TAIL_SWAY_DEG * cb)
        )
        applyBoneOffsetFromRest(
            "tail_02",
            ryDeg = (wc * WALK_TAIL_WAG_DEG * 0.7f * wb) + (cc * CLIMB_TAIL_SWAY_DEG * 0.6f * cb)
        )
    }

    private fun updateSkeletalAnimation(frameTimeNanos: Long) {
        val anim = animator ?: return
        val dtSec = if (lastFrameTimeNanos == 0L) {
            0.016f
        } else {
            ((frameTimeNanos - lastFrameTimeNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        }
        lastFrameTimeNanos = frameTimeNanos

        // 1. Primary body animation (Gentle_Idle / idle / walk / attack)
        if (activeAnimIndex in 0 until anim.animationCount) {
            if (animStartTimeNanos == 0L) animStartTimeNanos = frameTimeNanos
            val elapsedSec = if (!clipTimeSec.isNaN()) clipTimeSec
            else ((frameTimeNanos - animStartTimeNanos) / 1_000_000_000.0).toFloat()
            val timeSec = if (activeAnimDurationSec <= 0f) 0f
            else if (activeAnimLoop) elapsedSec % activeAnimDurationSec
            else {
                if (activeAnimName == "attack" && elapsedSec >= activeAnimDurationSec) {
                    isAttackPlaying = false
                    if (isAttackZoomActive) {
                        isAttackZoomActive = false
                        updateTargetCameraDistance()
                    }
                }
                // Filament wraps the time, so exactly the full length would show the first pose again
                elapsedSec.coerceAtMost((activeAnimDurationSec - 0.001f).coerceAtLeast(0f))
            }
            anim.applyAnimation(activeAnimIndex, timeSec)
            activeAnimTimeSec = timeSec
            if (previousAnimIndex >= 0) {
                val blend = elapsedSec / activeBlendSec
                if (blend < 1f) anim.applyCrossFade(previousAnimIndex, previousAnimTimeSec, blend)
                else previousAnimIndex = -1
            }
        }

        // 2. Layered mouth / viseme clip
        var faceSec = 0f
        if (activeMouthClipIndex in 0 until anim.animationCount) {
            if (mouthClipStartTimeNanos == 0L) mouthClipStartTimeNanos = frameTimeNanos
            val elapsedMouthSec = ((frameTimeNanos - mouthClipStartTimeNanos) / 1_000_000_000.0).toFloat()
            val mouthTimeSec = if (activeMouthClipDurationSec <= 0f) 0f
            else elapsedMouthSec % activeMouthClipDurationSec
            anim.applyAnimation(activeMouthClipIndex, mouthTimeSec)
            faceSec = mouthTimeSec
        }

        applyInertia(anim, activeAnimTimeSec, faceSec, dtSec)
        applyLean()
        applyTweaks()

        // 3. Procedural walk & climb offsets (spine is layered on top of live Gentle_Idle transform)
        applyProceduralMotion(dtSec)

        // 4. Recalculate GPU skinning matrices for all 25 bones
        anim.updateBoneMatrices()

        // 5. Apply explicit morph overrides or default closed mouth seal
        applyMorphWeights()
    }

    private fun inspectMorphTargets(loadedAsset: FilamentAsset) {
        val rm = engine.renderableManager
        var foundEntity = 0
        var foundCount = 0

        val namedEntity = loadedAsset.getFirstEntityByName("Character")
        if (namedEntity != 0) {
            val ri = rm.getInstance(namedEntity)
            if (ri != 0) {
                val count = rm.getMorphTargetCount(ri)
                if (count > 0) {
                    foundEntity = namedEntity
                    foundCount = count
                }
            }
        }

        if (foundEntity == 0) {
            for (entity in loadedAsset.entities) {
                val ri = rm.getInstance(entity)
                if (ri != 0) {
                    val count = rm.getMorphTargetCount(ri)
                    if (count > 0) {
                        foundEntity = entity
                        foundCount = count
                        break
                    }
                }
            }
        }

        morphTargetEntity = foundEntity
        morphTargetCount = foundCount
        morphOverrideWeights = FloatArray(foundCount) { Float.NaN }
        morphUploadBuffer = FloatArray(foundCount)
        hasActiveMorphOverride = false

        Log.d(TAG, "[DIAG] ($modelFileName) Morph targets: entity=$morphTargetEntity, count=$morphTargetCount")
    }

    private fun logAvailableAnimations(anim: Animator?) {
        if (anim == null) return
        Log.d(TAG, "[DIAG] ($modelFileName) Found ${anim.animationCount} animation clip(s):")
        for (i in 0 until anim.animationCount) {
            Log.d(TAG, "[DIAG]   [$i] name='${anim.getAnimationName(i)}', duration=${anim.getAnimationDuration(i)}s")
        }
    }

    fun setTargetOrientation(yawDegrees: Float, pitchDegrees: Float = 0f) {
        targetYaw = yawDegrees
        targetPitch = pitchDegrees
    }

    private fun updateCharacterOrientation() {
        val loadedAsset = asset ?: return
        val smoothing = 0.15f
        currentYaw += (targetYaw - currentYaw) * smoothing
        currentPitch += (targetPitch - currentPitch) * smoothing

        val tm = engine.transformManager
        val rootInstance = tm.getInstance(loadedAsset.root)
        if (rootInstance != 0) {
            Matrix.setIdentityM(transformMatrix, 0)
            Matrix.translateM(transformMatrix, 0, modelCenter[0], modelCenter[1], modelCenter[2])
            Matrix.rotateM(transformMatrix, 0, currentYaw, 0f, 1f, 0f)
            Matrix.rotateM(transformMatrix, 0, currentPitch, 1f, 0f, 0f)
            Matrix.translateM(transformMatrix, 0, -modelCenter[0], -modelCenter[1], -modelCenter[2])
            tm.setTransform(rootInstance, transformMatrix)
        }
    }

    private fun updateCameraZoom() {
        if (asset == null) return
        val delta = targetCameraDistanceMultiplier - currentCameraDistanceMultiplier
        if (abs(delta) < 0.001f) return
        currentCameraDistanceMultiplier += delta * CAMERA_ZOOM_SMOOTHING
        if (abs(targetCameraDistanceMultiplier - currentCameraDistanceMultiplier) < 0.001f) {
            currentCameraDistanceMultiplier = targetCameraDistanceMultiplier
        }
        applyCameraLookAt(currentCameraDistanceMultiplier)
    }

    private fun applyCameraLookAt(distanceMultiplier: Float) {
        val cameraDistance = modelMaxHalfExtent * distanceMultiplier
        camera.lookAt(
            modelCenter[0].toDouble(),
            (modelCenter[1] + modelMaxHalfExtent * 0.15f).toDouble(),
            (modelCenter[2] + cameraDistance).toDouble(),
            modelCenter[0].toDouble(),
            modelCenter[1].toDouble(),
            modelCenter[2].toDouble(),
            0.0, 1.0, 0.0
        )
    }

    private fun setupBalancedLighting() {
        val sh = FloatArray(27).apply {
            this[0] = 0.85f; this[1] = 0.85f; this[2] = 0.90f
            this[3] = 0.10f; this[4] = 0.10f; this[5] = 0.12f
        }
        indirectLight = IndirectLight.Builder()
            .irradiance(3, sh)
            .intensity(25_000.0f)
            .build(engine)
        scene.indirectLight = indirectLight

        addDirectionalLight(1.0f, 0.98f, 0.95f, 70_000.0f, -0.6f, -0.7f, -0.5f)
        addDirectionalLight(0.92f, 0.95f, 1.0f, 35_000.0f, 0.7f, 0.4f, -0.4f)
        addDirectionalLight(0.95f, 0.97f, 1.0f, 45_000.0f, 0.2f, -0.5f, 0.8f)
    }

    private fun addDirectionalLight(
        r: Float, g: Float, b: Float,
        intensity: Float,
        dx: Float, dy: Float, dz: Float
    ) {
        val entity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(r, g, b)
            .intensity(intensity)
            .direction(dx, dy, dz)
            .castShadows(false)
            .build(engine, entity)
        scene.addEntity(entity)
        lightEntities.add(entity)
    }

    private fun loadGlbFromAssets(fileName: String) {
        try {
            val bytes = context.assets.open(fileName).use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
                put(bytes)
                rewind()
            }

            val loadedAsset = assetLoader.createAsset(buffer) ?: return
            resourceLoader.loadResources(loadedAsset)
            loadedAsset.releaseSourceData()

            val rm = engine.renderableManager
            for (entity in loadedAsset.entities) {
                val ri = rm.getInstance(entity)
                if (ri != 0) rm.setCulling(ri, false)
            }

            scene.addEntities(loadedAsset.entities)
            asset = loadedAsset

            captureProceduralBoneRestPoses(loadedAsset)
            prepareInertia(loadedAsset)
            inspectMorphTargets(loadedAsset)
            animator = loadedAsset.instance?.animator
            logAvailableAnimations(animator)
            frameFixedCameraToModel(loadedAsset)

            val playedDefault = playAnimation(defaultAnimationName, loop = true)
            if (!playedDefault) {
                val fallbackName = animator?.takeIf { it.animationCount > 0 }?.getAnimationName(0)
                if (fallbackName != null) playAnimation(fallbackName, loop = true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "[DIAG] ($fileName) Exception during model loading", e)
        }
    }

    private fun frameFixedCameraToModel(loadedAsset: FilamentAsset) {
        val box = loadedAsset.boundingBox
        val center = box.center
        val halfExtent = box.halfExtent
        modelCenter = floatArrayOf(center[0], center[1], center[2])
        modelMaxHalfExtent = max(halfExtent[0], max(halfExtent[1], halfExtent[2]))
            .coerceAtLeast(0.1f)

        currentCameraDistanceMultiplier = normalCameraDistanceMultiplier
        targetCameraDistanceMultiplier = normalCameraDistanceMultiplier
        applyCameraLookAt(currentCameraDistanceMultiplier)
    }

    fun start() {
        if (!isRunning) {
            isRunning = true
            loggedFirstFrame = false
            lastFrameTimeNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    fun stop() {
        isRunning = false
        choreographer.removeFrameCallback(frameCallback)
    }

    fun destroy() {
        stop()
        clearMorphOverrides()
        clearMouthClip()
        boneRestMatrices.clear()
        boneEntities.clear()
        spineEntity = 0
        animator = null
        activeAnimIndex = -1
        activeAnimName = ""
        morphTargetEntity = 0
        morphTargetCount = 0
        uiHelper.detach()
        asset?.let {
            scene.removeEntities(it.entities)
            assetLoader.destroyAsset(it)
        }
        assetLoader.destroy()
        resourceLoader.destroy()
        materialProvider.destroyMaterials()
        materialProvider.destroy()

        scene.indirectLight = null
        indirectLight?.let { engine.destroyIndirectLight(it) }
        indirectLight = null

        lightEntities.forEach { entity ->
            scene.removeEntity(entity)
            EntityManager.get().destroy(entity)
        }
        lightEntities.clear()

        val cameraEntity = camera.entity
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)

        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroy()
    }
}