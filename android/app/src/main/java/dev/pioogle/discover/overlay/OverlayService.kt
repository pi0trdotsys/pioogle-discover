package dev.pioogle.discover.overlay

import android.animation.ValueAnimator
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.libraries.launcherclient.ILauncherOverlay
import com.google.android.libraries.launcherclient.ILauncherOverlayCallback
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.ImageLoader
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

    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var lastScrollProgress = 0f
    private var lastScrollTime = 0L
    private var velocity = 0f // postep na sekunde (dodatni = otwieranie)

    override fun onBind(intent: Intent): IBinder? {
        // Launcher podaje app://<pakiet>:<uid>?v=7&cv=9 - akceptujemy v>=3.
        val v = Uri.parse(intent.dataString ?: return null).getQueryParameter("v")?.toIntOrNull() ?: 0
        return if (v >= 3) binder else null
    }

    private val binder = object : ILauncherOverlay.Stub() {
        override fun startScroll() { main.post { animator?.cancel(); velocity = 0f; lastScrollTime = 0L } }
        override fun onScroll(progress: Float) { main.post { trackVelocity(progress); setProgress(progress) } }
        override fun endScroll() { main.post { settle() } }
        override fun windowAttached(lp: WindowManager.LayoutParams, cb: ILauncherOverlayCallback, flags: Int) {
            main.post { attach(lp, cb) }
        }
        override fun windowAttached2(bundle: Bundle, cb: ILauncherOverlayCallback) {
            @Suppress("DEPRECATION")
            val lp = bundle.getParcelable<WindowManager.LayoutParams>("layout_params") ?: return
            main.post { attach(lp, cb) }
        }
        override fun windowDetached(isChangingConfigurations: Boolean) { main.post { detach() } }
        override fun closeOverlay(flags: Int) { main.post { animateTo(0f, flags and 1 != 0) } }
        override fun openOverlay(flags: Int) { main.post { animateTo(1f, flags and 1 != 0) } }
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
        progress = 0f
        view.translationX = -width.toFloat()
        view.visibility = View.INVISIBLE
        // Okno dziedziczy token launchera z lp (typ aplikacyjny).
        wm?.addView(view, lp)
        runCatching { cb.overlayStatusChanged(1) } // 1 = nakladka podpieta (klient uwzglednia scroll tylko z ta flaga)
    }

    private fun detach() {
        animator?.cancel()
        root?.let { runCatching { wm?.removeView(it) } }
        root = null
        callback = null
        loaded = false
    }

    private fun trackVelocity(p: Float) {
        val now = SystemClock.uptimeMillis()
        if (lastScrollTime != 0L && now > lastScrollTime) {
            velocity = (p - lastScrollProgress) / ((now - lastScrollTime) / 1000f)
        }
        lastScrollProgress = p
        lastScrollTime = now
    }

    /** Po puszczeniu palca launcher nie dokancza ruchu: to usluga musi domknac lub zamknac panel. */
    private fun settle() {
        val open = when {
            velocity > 0.8f -> true
            velocity < -0.8f -> false
            else -> progress >= 0.3f
        }
        animateTo(if (open) 1f else 0f, true)
    }

    private fun animateTo(target: Float, animate: Boolean) {
        animator?.cancel()
        if (!animate || root == null) {
            setProgress(target)
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = (220 + 180 * kotlin.math.abs(target - progress)).toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener { setProgress(it.animatedValue as Float) }
            start()
        }
    }

    private fun setProgress(value: Float) {
        val p = value.coerceIn(0f, 1f)
        progress = p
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
        val imageWidth = width - dp(24)
        cards.forEach { c ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xFF1E2430.toInt())
                clipToOutline = true
                outlineProvider = roundedOutline(dp(16))
                setOnClickListener {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            if (c.imageUrl != null) {
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(0xFF2A3140.toInt())
                    visibility = View.GONE
                }
                card.addView(image, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, imageWidth * 9 / 16))
                loadImage(image, c.imageUrl, imageWidth)
            }
            val text = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(14))
            }
            text.addView(label(c.source.uppercase(), 11f, 0xFF7FB2FF.toInt()))
            text.addView(label(c.title, 17f, Color.WHITE))
            c.reason?.let { text.addView(label(it, 12f, Color.GRAY)) }
            card.addView(text)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(12), dp(6), dp(12), dp(6))
            l.addView(card, lp)
        }
    }

    private fun loadImage(view: ImageView, url: String, targetWidth: Int) {
        thread {
            val bmp = ImageLoader.load(url, targetWidth)
            if (bmp != null) main.post { view.setImageBitmap(bmp); view.visibility = View.VISIBLE }
        }
    }

    private fun roundedOutline(radius: Int) = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radius.toFloat())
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
