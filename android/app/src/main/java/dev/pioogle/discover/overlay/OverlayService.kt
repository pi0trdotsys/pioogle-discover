package dev.pioogle.discover.overlay

import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Outline
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.libraries.launcherclient.ILauncherOverlay
import com.google.android.libraries.launcherclient.ILauncherOverlayCallback
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.ImageLoader
import dev.pioogle.discover.data.Prefs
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
    private var root: SwipeCloseLayout? = null
    private var list: LinearLayout? = null
    private var refresh: SwipeRefreshLayout? = null
    private var contentBuilt = false
    private var width = 0

    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var lastScrollProgress = 0f
    private var lastScrollTime = 0L
    private var velocity = 0f // postep na sekunde (dodatni = otwieranie)

    // Stan listy artykulow.
    private var items: List<Card> = emptyList()
    private var limit = PAGE
    private var loading = false
    private var exhausted = false
    private var shownRevision = -1

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
    }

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
        // Launcher potrafi podpiac okno ponownie przy kazdym odblokowaniu; nie przebudowuj, jesli to to samo okno.
        if (root != null && callback === cb) return
        detach()
        callback = cb
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        // Lekka powloka; tresc budowana przy pierwszym otwarciu.
        val view = SwipeCloseLayout(this)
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
        contentBuilt = false
        list = null
        refresh = null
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
        if (p > 0f && !contentBuilt) buildContent()
        else if (p > 0f && contentBuilt && shownRevision != Prefs.revision) reloadForNewSettings()
        runCatching { callback?.overlayScrollChanged(p) }
    }

    // ---- dane ----

    private fun reloadForNewSettings() {
        items = emptyList()
        limit = PAGE
        exhausted = false
        list?.let { while (it.childCount > 1) it.removeViewAt(1) }
        showInitial()
    }

    private fun showInitial() {
        shownRevision = Prefs.revision
        val cached = cache
        if (cached != null && cacheRevision == Prefs.revision && SystemClock.elapsedRealtime() - cachedAt < CACHE_TTL_MS) {
            items = cached
            render()
        } else {
            fetch(Mode.INITIAL)
        }
    }

    private enum class Mode { INITIAL, REFRESH, MORE }

    private fun fetch(mode: Mode) {
        if (loading) {
            if (mode == Mode.REFRESH) refresh?.isRefreshing = false
            return
        }
        loading = true
        val wanted = when (mode) {
            Mode.MORE -> limit + PAGE
            Mode.REFRESH -> maxOf(limit, PAGE)
            Mode.INITIAL -> PAGE
        }.coerceAtMost(MAX_ITEMS)
        thread {
            val result = runCatching { FeedRepository.load(wanted) }
            main.post {
                loading = false
                refresh?.isRefreshing = false
                result.onSuccess { fresh ->
                    val known = items.map { it.id }.toSet()
                    val newOnes = fresh.filter { it.id !in known }
                    limit = wanted
                    when (mode) {
                        Mode.INITIAL -> items = fresh
                        // Odswiezenie: nowe na gore, reszta jak byla.
                        Mode.REFRESH -> {
                            items = newOnes + items.filter { old -> fresh.any { it.id == old.id } }.ifEmpty { fresh }
                            if (newOnes.isEmpty()) toast("Brak nowych artykulow")
                        }
                        Mode.MORE -> {
                            items = items + newOnes
                            exhausted = newOnes.isEmpty() || wanted >= MAX_ITEMS
                        }
                    }
                    if (mode != Mode.MORE) {
                        cache = items
                        cacheRevision = Prefs.revision
                        cachedAt = SystemClock.elapsedRealtime()
                    }
                    render()
                }.onFailure {
                    if (items.isEmpty()) {
                        list?.addView(label("Nie udalo sie pobrac wiadomosci. Pociagnij w dol, aby odswiezyc.", 14f, Color.LTGRAY))
                    } else {
                        toast("Brak polaczenia")
                    }
                }
            }
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---- widok ----

    private fun render() {
        val l = list ?: return
        while (l.childCount > 1) l.removeViewAt(1)
        val imageWidth = width - dp(24)
        items.forEach { c ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(0xCC1A2140.toInt())
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), 0x26FFFFFF)
                }
                clipToOutline = true
                outlineProvider = roundedOutline(dp(16))
                setOnClickListener { open(c.url) }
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

    private fun open(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }.onFailure { toast("Nie mozna otworzyc artykulu") }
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

    /** Buduje tresc dopiero przy pierwszym otwarciu, zeby podpiecie okna po odblokowaniu bylo tanie. */
    private fun buildContent() {
        val shell = root ?: return
        contentBuilt = true
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list = content
        content.addView(header())
        val scroll = ScrollView(this).apply {
            addView(content)
            setOnScrollChangeListener { v, _, y, _, _ ->
                val sv = v as ScrollView
                val bottom = sv.getChildAt(0).height - sv.height
                if (!exhausted && !loading && items.isNotEmpty() && y >= bottom - dp(600)) fetch(Mode.MORE)
            }
        }
        val sr = SwipeRefreshLayout(this).apply {
            setColorSchemeColors(0xFF4285F4.toInt(), 0xFFEA4335.toInt(), 0xFFFBBC05.toInt(), 0xFF34A853.toInt())
            setProgressBackgroundColorSchemeColor(0xFF1A2140.toInt())
            setProgressViewOffset(false, statusBarHeight(), statusBarHeight() + dp(64))
            setOnRefreshListener { fetch(Mode.REFRESH) }
            addView(scroll)
        }
        refresh = sr
        shell.addView(sr, FrameLayout.LayoutParams(-1, -1, Gravity.TOP))
        showInitial()
    }

    /** Naglowek w stylu Google Discover: kolorowe logo "Pioogle" i szary napis "Discover". */
    private fun header(): TextView {
        val colors = listOf(0xFF4285F4, 0xFFEA4335, 0xFFFBBC05, 0xFF4285F4, 0xFF34A853, 0xFFEA4335, 0xFFFBBC05).map { it.toInt() }
        val name = "Pioogle"
        val sb = SpannableStringBuilder(name + " Discover")
        name.indices.forEach { i ->
            sb.setSpan(ForegroundColorSpan(colors[i]), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        sb.setSpan(ForegroundColorSpan(0xFFB0B7C3.toInt()), name.length, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return TextView(this).apply {
            text = sb
            textSize = 26f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(dp(20), statusBarHeight() + dp(28), dp(16), dp(16))
        }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun label(text: String, sp: Float, color: Int) = TextView(this).apply {
        this.text = text
        textSize = sp
        setTextColor(color)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /**
     * Korzen panelu: przechwytuje poziome przeciagniecie w lewo i zamyka panel (launcher nie przekazuje
     * dotyku do uslugi, wiec zamykanie gestem musi obsluzyc sam panel).
     */
    private inner class SwipeCloseLayout(context: Context) : FrameLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startProgress = 1f
        private var dragging = false

        init {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF070B18.toInt(), 0xFF0E1330.toInt(), 0xFF1A1240.toInt()),
            )
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; dragging = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (!dragging && dx < -slop && -dx > 1.5f * kotlin.math.abs(dy)) {
                        dragging = true
                        animator?.cancel()
                        startProgress = progress
                        velocity = 0f
                        lastScrollTime = 0L
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }
            }
            return false
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    val p = (startProgress + (ev.x - downX) / width).coerceIn(0f, 1f)
                    trackVelocity(p)
                    setProgress(p)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    dragging = false
                    settle()
                }
            }
            return dragging || ev.actionMasked == MotionEvent.ACTION_DOWN
        }
    }

    private companion object {
        const val PAGE = 20
        const val MAX_ITEMS = 100
        const val CACHE_TTL_MS = 5 * 60 * 1000L
        var cache: List<Card>? = null
        var cachedAt = 0L
        var cacheRevision = -1
    }
}
