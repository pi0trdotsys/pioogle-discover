package dev.pioogle.discover.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.libraries.launcherclient.ILauncherOverlay
import com.google.android.libraries.launcherclient.ILauncherOverlayCallback
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import kotlin.concurrent.thread

/**
 * Usluga feedu dla Lawnchair (protokol Google "-1 screen").
 * Launcher binduje ja z akcja com.android.launcher3.WINDOW_OVERLAY i steruje
 * przez ILauncherOverlay. NIE TESTOWANE na urzadzeniu - patrz docs/ANDROID.md.
 */
class OverlayService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var callback: ILauncherOverlayCallback? = null
    private var wm: WindowManager? = null
    private var root: FrameLayout? = null
    private var list: LinearLayout? = null
    private var width = 0
    private var loaded = false

    override fun onBind(intent: Intent): IBinder? {
        // Launcher podaje app://<pakiet>:<uid>?v=7&cv=9 - akceptujemy v>=3.
        val v = Uri.parse(intent.dataString ?: return null).getQueryParameter("v")?.toIntOrNull() ?: 0
        return if (v >= 3) binder else null
    }

    private val binder = object : ILauncherOverlay.Stub() {
        override fun startScroll() {}
        override fun onScroll(progress: Float) { main.post { slide(progress) } }
        override fun endScroll() {}
        override fun windowAttached(lp: WindowManager.LayoutParams, cb: ILauncherOverlayCallback, flags: Int) {
            main.post { attach(lp, cb) }
        }
        override fun windowAttached2(bundle: Bundle, cb: ILauncherOverlayCallback) {
            @Suppress("DEPRECATION")
            val lp = bundle.getParcelable<WindowManager.LayoutParams>("layout_params") ?: return
            main.post { attach(lp, cb) }
        }
        override fun windowDetached(isChangingConfigurations: Boolean) { main.post { detach() } }
        override fun closeOverlay(flags: Int) { main.post { slide(0f) } }
        override fun openOverlay(flags: Int) { main.post { slide(1f) } }
        override fun onPause() {}
        override fun onResume() {}
        override fun requestVoiceDetection(start: Boolean) {}
        override fun getVoiceSearchLanguage(): String? = null
        override fun isVoiceDetectionRunning(): Boolean = false
        override fun hasOverlayContent(): Boolean = true
        override fun unusedMethod() {}
        override fun setActivityState(flags: Int) {}
        override fun startSearch(data: ByteArray?, bundle: Bundle?): Boolean = false
    }

    private fun attach(lp: WindowManager.LayoutParams, cb: ILauncherOverlayCallback) {
        detach()
        callback = cb
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = buildView()
        root = view
        width = resources.displayMetrics.widthPixels
        view.translationX = -width.toFloat()
        view.visibility = View.INVISIBLE
        // Okno dziedziczy token launchera z lp (typ aplikacyjny).
        wm?.addView(view, lp)
        runCatching { cb.overlayStatusChanged(1) } // wzorzec Google: 1 = nakladka podpieta
    }

    private fun detach() {
        root?.let { runCatching { wm?.removeView(it) } }
        root = null
        callback = null
        loaded = false
    }

    private fun slide(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        root?.translationX = -(1f - p) * width
        root?.visibility = if (p > 0f) View.VISIBLE else View.INVISIBLE
        if (p > 0f) ensureLoaded()
        runCatching { callback?.overlayScrollChanged(p) }
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        thread {
            val cards = runCatching { FeedRepository.load() }
            main.post {
                cards.onSuccess { render(it) }.onFailure {
                    loaded = false
                    list?.addView(label("Nie udalo sie pobrac wiadomosci.", 14f, Color.LTGRAY))
                }
            }
        }
    }

    private fun render(cards: List<Card>) {
        val l = list ?: return
        while (l.childCount > 1) l.removeViewAt(1)
        cards.forEach { c ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setBackgroundColor(0xFF1E2430.toInt())
                setOnClickListener {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            card.addView(label(c.source.uppercase(), 11f, 0xFF7FB2FF.toInt()))
            card.addView(label(c.title, 16f, Color.WHITE))
            c.reason?.let { card.addView(label(it, 12f, Color.GRAY)) }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(12), dp(6), dp(12), dp(6))
            l.addView(card, lp)
        }
    }

    private fun buildView(): FrameLayout {
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list = content
        content.addView(label("Pioogle Discover", 22f, Color.WHITE).apply { setPadding(dp(16), dp(32), dp(16), dp(12)) })
        val scroll = ScrollView(this).apply { addView(content) }
        return FrameLayout(this).apply {
            setBackgroundColor(0xFF0F131A.toInt())
            addView(scroll, FrameLayout.LayoutParams(-1, -1, Gravity.TOP))
        }
    }

    private fun label(text: String, sp: Float, color: Int) = TextView(this).apply {
        this.text = text
        textSize = sp
        setTextColor(color)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
