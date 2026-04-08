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
import com.nothing.ketchum.GlyphMatrixManager
import com.nothing.ketchum.GlyphToy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

class Phone3GlyphToyService : Service() {

    private var gm: GlyphMatrixManager? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var animationJob: Job? = null
    private var showingHeart = true

    private var animFrames: Array<IntArray>? = null
    private var animFps = 30

    // ── Glyph Button messenger ───────────────────────────────────────────

    private val serviceHandler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                GlyphToy.MSG_GLYPH_TOY -> {
                    val data = msg.data ?: return
                    if (!data.containsKey(GlyphToy.MSG_GLYPH_TOY_DATA)) return
                    when (data.getString(GlyphToy.MSG_GLYPH_TOY_DATA)) {
                        GlyphToy.EVENT_CHANGE -> onGlyphLongPress()
                        GlyphToy.EVENT_AOD -> displayHeartFrame()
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
        loadAnimation()
        val manager = GlyphMatrixManager.getInstance(applicationContext)
            ?: return serviceMessenger.binder
        gm = manager
        manager.init(object : GlyphMatrixManager.Callback {
            override fun onServiceConnected(name: ComponentName?) {
                manager.register(Glyph.DEVICE_23112)
                displayHeartFrame()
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

    // ── Load animation from assets ───────────────────────────────────────

    private fun loadAnimation() {
        if (animFrames != null) return
        val json = assets.open(ANIM_ASSET).bufferedReader().use { it.readText() }
        val root = JSONObject(json)
        animFps = root.optInt("fps", 30)
        val arr = root.getJSONArray("frames")
        animFrames = Array(arr.length()) { i ->
            val row = arr.getJSONArray(i)
            IntArray(row.length()) { j -> row.getInt(j) }
        }
    }

    // ── Interaction ──────────────────────────────────────────────────────

    private fun onGlyphLongPress() {
        animationJob?.cancel()
        if (showingHeart) {
            playFullAnimation()
        } else {
            displayHeartFrame()
        }
        showingHeart = !showingHeart
    }

    /** Show frame 0 (fully-lit heart) as the idle / AOD state. */
    private fun displayHeartFrame() {
        val manager = gm ?: return
        val frames = animFrames ?: return
        manager.setMatrixFrame(frames[HEART_IDLE_FRAME])
    }

    /** Play every frame from the JSON at the recorded fps. */
    private fun playFullAnimation() {
        val frames = animFrames ?: return
        animationJob = scope.launch {
            val manager = gm ?: return@launch
            val delayMs = 1000L / animFps
            for (frame in frames) {
                manager.setMatrixFrame(frame)
                delay(delayMs)
            }
        }
    }

    private companion object {
        const val ANIM_ASSET = "heart_animation.json"
        const val HEART_IDLE_FRAME = 8
    }
}
