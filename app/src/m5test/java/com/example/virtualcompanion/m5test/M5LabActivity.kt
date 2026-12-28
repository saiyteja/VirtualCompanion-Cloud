package com.example.virtualcompanion.m5test

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.TextureView
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.example.virtualcompanion.renderer.FilamentRenderer
import com.google.android.filament.Engine
import com.google.android.filament.gltfio.FilamentAsset
import java.io.File
import kotlin.math.abs

/**
 * Test screen of the m5test build only. Drives the app's own, unchanged FilamentRenderer and measures it.
 * The renderer keeps its model private, so the bone and slider checks read it through reflection.
 *
 * Can also be driven over adb, for example:
 *   adb shell am start -n com.example.virtualcompanion.m5test/com.example.virtualcompanion.m5test.M5LabActivity --es do "yaw:65,walk:1"
 *   commands: model:m6|m5|v12  slider:N  clip:NAME  yaw:D  walk:0|1  climb:0|1  check:1  measure:1  panel:0|1
 */
class M5LabActivity : ComponentActivity() {

    private companion object {
        const val TAG = "M5Lab"
        val MODELS = mapOf("M7" to "orange-creature-m7.glb", "M6" to "orange-creature-m6.glb", "M5" to "orange-creature-m5.glb", "v12" to "orange-creature-mobile-preview-v12.glb")
        const val HOLD_MS = 600_000L
        const val GRAB_W = 660 // size of the pictures compared in the slider check
        const val GRAB_H = 607
        const val WARM_UP_MS = 1_500L
        const val MEASURE_MS = 10_000L
        const val SETTLE_PICTURES = 45 // the renderer turns smoothly, so give it time to face the front

        // The camera and size the overlay uses (CompanionService)
        const val HEIGHT_RATIO = 0.92f
        const val SIZE_DP = 220f

        val BONES = listOf(
            "root", "hips", "spine", "chest", "neck", "head",
            "tail_01", "tail_02", "tail_03", "tail_04", "tail_05"
        )
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var stage: FrameLayout
    private lateinit var output: TextView
    private lateinit var panel: LinearLayout
    private var view: TextureView? = null
    private var renderer: FilamentRenderer? = null
    private var shown = "M7"
    private var slider = -1
    private var loadMs = 0L
    private var framesShown = 0
    private val lines = ArrayDeque<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        // Two coloured halves: a character window that is not transparent would be seen at once
        val back = LinearLayout(this).apply {
            addView(android.view.View(context).apply { setBackgroundColor(Color.rgb(95, 150, 175)) }, LinearLayout.LayoutParams(0, -1, 1f))
            addView(android.view.View(context).apply { setBackgroundColor(Color.rgb(235, 235, 225)) }, LinearLayout.LayoutParams(0, -1, 1f))
        }
        stage = FrameLayout(this)
        output = TextView(this).apply { textSize = 11f; setTextColor(Color.WHITE); setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0) }

        fun row(vararg buttons: Pair<String, () -> Unit>) = HorizontalScrollView(this).apply {
            addView(LinearLayout(context).apply {
                buttons.forEach { (label, action) ->
                    addView(Button(context).apply {
                        text = label; isAllCaps = false; textSize = 12f
                        backgroundTintList = ColorStateList.valueOf(Color.rgb(70, 80, 100)); setTextColor(Color.WHITE)
                        setOnClickListener { action() }
                    })
                }
            })
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(225, 25, 28, 36))
            addView(row("M7" to { load("M7") }, "M6" to { load("M6") }, "M5" to { load("M5") }, "v12" to { load("v12") }, "Check bones + sliders" to { check() }, "Measure 10 s" to { measure() }))
            addView(row("Slider ◀" to { stepSlider(-1) }, "Slider ▶" to { stepSlider(1) }, "Neutral" to { showSlider(-1) }, "Say A E I O U" to { speak() }))
            addView(row("Front" to { yaw(0f) }, "Right" to { yaw(65f) }, "Left" to { yaw(-65f) }, "Stand" to { move(false, false) }, "Walk" to { move(true, false) }, "Climb (old code)" to { move(false, true) }))
            addView(row("New idle" to { body("Gentle_Idle", 0f) }, "New walk" to { body("Walk", 65f) }, "New climb up" to { body("Climb_Up", 80f) }, "New climb down" to { body("Climb_Down", 80f) }))
            addView(ScrollView(context).apply { addView(output) }, LinearLayout.LayoutParams(-1, (170 * d).toInt()))
        }
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(back, FrameLayout.LayoutParams(-1, -1))
            addView(stage, FrameLayout.LayoutParams(-1, -1))
            addView(panel, FrameLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        })
        say("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.SUPPORTED_ABIS.first()}")
        load("M7")
        run(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        run(intent)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        renderer?.destroy()
        renderer = null
        super.onDestroy()
    }

    private fun run(intent: Intent) {
        intent.getStringExtra("do")?.split(",")?.forEach { step ->
            val (name, value) = step.split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            when (name) {
                "model" -> MODELS.keys.firstOrNull { it.equals(value, true) }?.let { load(it) }
                "slider" -> showSlider(value.toInt())
                "clip" -> renderer?.playMouthClip(value, HOLD_MS)
                "body" -> body(value, null)
                "yaw" -> yaw(value.toFloat())
                "walk" -> move(value == "1", false)
                "climb" -> move(false, value == "1")
                "check" -> check()
                "measure" -> measure()
                "panel" -> panel.visibility = if (value == "1") android.view.View.VISIBLE else android.view.View.GONE
            }
        }
    }

    private fun say(text: String) {
        Log.i(TAG, text)
        lines.addFirst(text)
        while (lines.size > 60) lines.removeLast()
        output.text = lines.joinToString("\n")
        File(filesDir, "m5_lab_log.txt").appendText(text + "\n")
    }

    private fun load(model: String) {
        handler.removeCallbacksAndMessages(null)
        renderer?.destroy()
        stage.removeAllViews()
        shown = model
        slider = -1

        val d = resources.displayMetrics.density
        val texture = TextureView(this)
        val start = SystemClock.elapsedRealtime()
        val r = FilamentRenderer(this, texture, MODELS.getValue(model), "Gentle_Idle", HEIGHT_RATIO, true)
        loadMs = SystemClock.elapsedRealtime() - start
        countFrames(texture)
        stage.addView(texture, FrameLayout.LayoutParams((SIZE_DP * d).toInt(), (SIZE_DP * d * HEIGHT_RATIO).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = (40 * d).toInt() })
        view = texture
        renderer = r
        r.start()
        say("${name()}: loaded in $loadMs ms, ${r.getMorphTargetCount()} sliders")
    }

    private fun name() = shown

    /** Counts the pictures that really arrive on screen, and passes everything on to Filament's own listener. */
    private fun countFrames(texture: TextureView) {
        val inner = texture.surfaceTextureListener ?: return
        texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = inner.onSurfaceTextureAvailable(s, w, h)
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = inner.onSurfaceTextureSizeChanged(s, w, h)
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = inner.onSurfaceTextureDestroyed(s)
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) { framesShown++; inner.onSurfaceTextureUpdated(s) }
        }
    }

    private inline fun <reified T> hidden(field: String): T? =
        FilamentRenderer::class.java.getDeclaredField(field).apply { isAccessible = true }.get(renderer) as? T

    private fun sliderNames(): List<String> {
        val asset = hidden<FilamentAsset>("asset") ?: return emptyList()
        return asset.getMorphTargetNames(asset.getFirstEntityByName("Character")).toList()
    }

    private fun showSlider(index: Int) {
        val r = renderer ?: return
        r.clearMouthClip()
        slider = index
        if (index < 0) { r.clearMorphOverrides(); say("Neutral face"); return }
        val ok = r.triggerMorphExpression(mapOf(index to 1f), HOLD_MS)
        say("Slider $index ${sliderNames().getOrElse(index) { "?" }}${if (ok) "" else ": NOT accepted"}")
    }

    private fun stepSlider(by: Int) {
        val n = renderer?.getMorphTargetCount() ?: 0
        if (n > 0) showSlider(((if (slider < 0 && by < 0) 0 else slider) + by).mod(n))
    }

    private fun speak() {
        renderer?.clearMorphOverrides()
        listOf("A", "E", "I", "O", "U").forEachIndexed { i, v ->
            handler.postDelayed({ if (renderer?.playMouthClip("Viseme_$v", 900L) != true) say("Clip Viseme_$v is missing") }, i * 900L)
        }
        say("Speaking A E I O U")
    }

    private fun yaw(degrees: Float) { renderer?.setTargetOrientation(degrees, 0f); say("Turned to $degrees°") }

    /** Plays one of M7's own movements. The normal app does not use them yet. */
    private fun body(clip: String, degrees: Float?) {
        renderer?.setWalking(false)
        renderer?.setClimbing(false)
        val ok = renderer?.playAnimation(clip) == true
        if (degrees != null) yaw(degrees)
        say(if (ok) "Playing $clip" else "${name()} has no clip $clip")
    }

    private fun move(walk: Boolean, climb: Boolean) {
        renderer?.playAnimation("Gentle_Idle")
        renderer?.setWalking(walk)
        renderer?.setClimbing(climb)
        say(if (walk) "Walking" else if (climb) "Climbing with the existing v12 code (the real climb is \"New climb up\")" else "Standing")
    }

    // --- Automatic check ---

    private fun check() {
        val r = renderer ?: return
        val asset = hidden<FilamentAsset>("asset")
        val engine = hidden<Engine>("engine")
        if (asset == null || engine == null) { say("CHECK FAILED: the model did not load"); return }
        move(false, false); yaw(0f); showSlider(-1)
        if (shown != "v12") r.playAnimation("Viseme_A") // moves no body bone, so the pictures differ by the slider alone

        // Bones: each joint must have a transform, and turning it must move the joints below it
        val tm = engine.transformManager
        val joints = asset.instance.getJointsAt(0)
        val names = joints.map { asset.getName(it) ?: "?" }
        val reacts = joints.count { joint ->
            val i = tm.getInstance(joint)
            if (i == 0) return@count false
            val before = tm.getTransform(i, FloatArray(16))
            val turned = before.copyOf().also { android.opengl.Matrix.rotateM(it, 0, 20f, 1f, 0f, 0f) }
            tm.setTransform(i, turned)
            val after = tm.getTransform(i, FloatArray(16))
            tm.setTransform(i, before)
            before.indices.any { abs(before[it] - after[it]) > 1e-3f }
        }
        say("${name()} bones: ${joints.size} found, $reacts can be moved, ${names.toSet().size} different names")
        val missing = BONES.filter { it !in names }
        if (shown != "v12") say(if (missing.isEmpty() && joints.size == 54) "PASS all 54 bones" else "FAIL bones, missing: $missing")

        // Sliders: compare the picture with the neutral face, against the normal flicker between two neutral pictures
        val sliders = sliderNames()
        val results = mutableListOf<String>()
        afterPictures(SETTLE_PICTURES) {
            val base = grab() ?: return@afterPictures
            val cornerAlpha = listOf(0, GRAB_W - 1, base.size - GRAB_W, base.size - 1).maxOf { Color.alpha(base[it]) }
            say("Background transparent: ${cornerAlpha <= 4} (corner opacity $cornerAlpha of 255)")
            afterPictures(3) {
                val noise = changed(base, grab() ?: return@afterPictures)
                fun next(i: Int) {
                    if (i >= sliders.size) {
                        r.clearMorphOverrides()
                        r.playAnimation("Gentle_Idle")
                        say("${name()} sliders: ${results.size} of ${sliders.size} change the picture (flicker $noise px)")
                        say("No visible change: ${sliders - results.toSet()} (Mouth_Close and Mouth_Seal_Corrective are meant to do nothing on the new character)")
                        return
                    }
                    r.triggerMorphExpression(mapOf(i to 1f), HOLD_MS)
                    afterPictures(3) {
                        val px = grab()?.let { changed(base, it) } ?: 0
                        Log.i(TAG, "slider $i ${sliders[i]}: $px px")
                        if (px > noise * 2 + 8) results += sliders[i]
                        next(i + 1)
                    }
                }
                next(0)
            }
        }
    }

    /** Runs [action] once [count] more pictures have arrived on screen, however slow the device is. */
    private fun afterPictures(count: Int, action: () -> Unit) {
        val until = framesShown + count
        handler.post(object : Runnable {
            override fun run() { if (framesShown >= until) action() else handler.postDelayed(this, 30L) }
        })
    }

    private fun grab(): IntArray? {
        val b = view?.getBitmap(GRAB_W, GRAB_H) ?: return null
        return IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height); b.recycle() }
    }

    // Weighted by transparency: Filament's dithering leaves invisible noise in the see-through pixels
    private fun changed(a: IntArray, b: IntArray): Int = a.indices.count { i ->
        fun part(p: Int, shift: Int) = ((p shr shift) and 255) * Color.alpha(p) / 255
        listOf(16, 8, 0).sumOf { abs(part(a[i], it) - part(b[i], it)) } > 60
    }

    // --- Measurement ---

    private fun measure() {
        say("Measuring ${name()} for ${MEASURE_MS / 1000} s, please wait")
        handler.postDelayed({
            val gaps = ArrayList<Long>()
            var last = 0L
            val cpu0 = android.os.Process.getElapsedCpuTime()
            val shown0 = framesShown
            val t0 = SystemClock.elapsedRealtime()
            Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
                override fun doFrame(now: Long) {
                    if (last != 0L) gaps += now - last
                    last = now
                    val ms = SystemClock.elapsedRealtime() - t0
                    if (ms < MEASURE_MS) { Choreographer.getInstance().postFrameCallback(this); return }
                    val sorted = gaps.sorted()
                    val m = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
                    fun mb(key: String) = (m.getMemoryStat(key)?.toLongOrNull() ?: 0L) / 1024
                    say(
                        "RESULT ${name()}: %.1f pictures/s shown, slowest 5%% of frames over %.1f ms, processor %.0f%% of one core, load %d ms, memory total %d MB (graphics %d, native %d, code %d)".format(
                            (framesShown - shown0) * 1000f / ms, sorted[(sorted.size * 95 / 100).coerceAtMost(sorted.size - 1)] / 1e6f,
                            (android.os.Process.getElapsedCpuTime() - cpu0) * 100f / ms, loadMs,
                            mb("summary.total-pss"), mb("summary.graphics"), mb("summary.native-heap"), mb("summary.code")
                        )
                    )
                    if (mb("summary.graphics") == 0L) say("(this device does not report graphics memory)")
                }
            })
        }, WARM_UP_MS)
    }
}
