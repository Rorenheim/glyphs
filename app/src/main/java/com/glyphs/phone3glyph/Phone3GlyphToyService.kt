package com.glyphs.phone3glyph

import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphMatrixFrame
import com.nothing.ketchum.GlyphMatrixManager
import com.nothing.ketchum.GlyphMatrixObject
import com.nothing.ketchum.GlyphToy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

class Phone3GlyphToyService : Service() {

    private var gm: GlyphMatrixManager? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var animationJob: Job? = null
    private var showingHeart = true

    // ── Glyph Button messenger ───────────────────────────────────────────

    private val serviceHandler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                GlyphToy.MSG_GLYPH_TOY -> {
                    val data = msg.data ?: return
                    if (!data.containsKey(GlyphToy.MSG_GLYPH_TOY_DATA)) return
                    when (data.getString(GlyphToy.MSG_GLYPH_TOY_DATA)) {
                        GlyphToy.EVENT_CHANGE -> onGlyphLongPress()
                        GlyphToy.EVENT_AOD -> displayHeart()
                        else -> {}
                    }
                }
                else -> super.handleMessage(msg)
            }
        }
    }

    private val serviceMessenger = Messenger(serviceHandler)

    // ── Service lifecycle ────────────────────────────────────────────────

    override fun onBind(intent: Intent?): IBinder {
        val manager = GlyphMatrixManager.getInstance(applicationContext)
            ?: return serviceMessenger.binder
        gm = manager
        manager.init(object : GlyphMatrixManager.Callback {
            override fun onServiceConnected(name: ComponentName?) {
                manager.register(Glyph.DEVICE_23112)
                displayHeart()
            }
            override fun onServiceDisconnected(name: ComponentName?) {}
        })
        return serviceMessenger.binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        animationJob?.cancel()
        scope.cancel()
        gm?.turnOff()
        gm?.unInit()
        gm = null
        return false
    }

    // ── Interaction ──────────────────────────────────────────────────────

    private fun onGlyphLongPress() {
        animationJob?.cancel()
        if (showingHeart) {
            runExplosionSequence()
        } else {
            displayHeart()
        }
        showingHeart = !showingHeart
    }

    // ── Heart (idle state) ───────────────────────────────────────────────

    private fun displayHeart() {
        val manager = gm ?: return
        val frame = IntArray(MATRIX_SIZE)
        for ((x, y) in HEART_PIXELS) {
            frame[y * SIDE + x] = MAX_BRIGHT
        }
        manager.setMatrixFrame(frame)
    }

    // ── Explosion → sprinkles → "luv u" ─────────────────────────────────

    private fun runExplosionSequence() {
        animationJob = scope.launch {
            val manager = gm ?: return@launch

            // -- Phase 1: heart pixels explode outward (~1.2 s) --
            val particles = HEART_PIXELS.map { (px, py) ->
                val dx = px - CENTER_X
                val dy = py - CENTER_Y
                val spread = 0.7f + Random.nextFloat() * 0.6f
                Particle(
                    x = px.toFloat(),
                    y = py.toFloat(),
                    vx = dx * 0.18f * spread + (Random.nextFloat() - 0.5f) * 0.4f,
                    vy = dy * 0.18f * spread + (Random.nextFloat() - 0.5f) * 0.4f,
                    brightness = MAX_BRIGHT,
                )
            }

            repeat(EXPLOSION_FRAMES) {
                val buf = IntArray(MATRIX_SIZE)
                for (p in particles) {
                    p.x += p.vx
                    p.y += p.vy
                    p.brightness = max(0, p.brightness - EXPLOSION_FADE_STEP)
                    val ix = p.x.roundToInt()
                    val iy = p.y.roundToInt()
                    if (ix in 0 until SIDE && iy in 0 until SIDE && p.brightness > 0) {
                        val idx = iy * SIDE + ix
                        buf[idx] = max(buf[idx], p.brightness)
                    }
                }
                manager.setMatrixFrame(buf)
                delay(FRAME_MS)
            }

            // -- Phase 2: sprinkles rain (~1.4 s) --
            repeat(SPRINKLE_FRAMES) { i ->
                val buf = IntArray(MATRIX_SIZE)
                val count = if (i < 10) 15 + i * 3 else max(8, 45 - i * 2)
                repeat(count) {
                    buf[Random.nextInt(MATRIX_SIZE)] = Random.nextInt(600, MAX_BRIGHT)
                }
                manager.setMatrixFrame(buf)
                delay(70)
            }

            // -- Phase 3: brief dark pause --
            manager.setMatrixFrame(IntArray(MATRIX_SIZE))
            delay(250)

            // -- Phase 4: "luv u" fades in --
            displayLuvU(manager)
        }
    }

    private fun displayLuvU(manager: GlyphMatrixManager) {
        val textObj = GlyphMatrixObject.Builder()
            .setText("luv u")
            .setPosition(0, 8)
            .setBrightness(MAX_BRIGHT_OBJ)
            .build()
        val frame = GlyphMatrixFrame.Builder()
            .addTop(textObj)
            .build(applicationContext)
        manager.setMatrixFrame(frame.render())
    }

    // ── Data ─────────────────────────────────────────────────────────────

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var brightness: Int,
    )

    private companion object {
        const val SIDE = 25
        const val MATRIX_SIZE = SIDE * SIDE
        const val MAX_BRIGHT = 2047
        const val MAX_BRIGHT_OBJ = 255
        const val FRAME_MS = 50L
        const val EXPLOSION_FRAMES = 24
        const val EXPLOSION_FADE_STEP = 85
        const val SPRINKLE_FRAMES = 20

        const val CENTER_X = 12f
        const val CENTER_Y = 11.5f

        /** Heart shape on the 25×25 grid, symmetric around x = 12. */
        val HEART_PIXELS: List<Pair<Int, Int>> = buildList {
            fun row(y: Int, vararg ranges: IntRange) {
                for (r in ranges) for (x in r) add(x to y)
            }
            row(3,  4..9,   15..20)
            row(4,  3..10,  14..21)
            row(5,  2..11,  13..22)
            row(6,  1..23)
            row(7,  1..23)
            row(8,  1..23)
            row(9,  1..23)
            row(10, 2..22)
            row(11, 2..22)
            row(12, 3..21)
            row(13, 4..20)
            row(14, 5..19)
            row(15, 7..17)
            row(16, 8..16)
            row(17, 9..15)
            row(18, 10..14)
            row(19, 11..13)
            row(20, 12..12)
        }
    }
}
