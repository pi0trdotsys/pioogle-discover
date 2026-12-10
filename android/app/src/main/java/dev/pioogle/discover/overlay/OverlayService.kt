package dev.pioogle.discover.overlay

import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import androidx.core.graphics.ColorUtils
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
import dev.pioogle.discover.R
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.Freshness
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
    private var anchor: View? = null
    private var prefetched: List<Card>? = null
    private var prefetchedWanted = 0
    private var prefetchedRev = -1
    private var prefetching = false
    /** Czy trwa „wizyta” (panel otwarty) – do liczenia nowych od ostatniej wizyty. */
    private var visitOpen = false
    private val pal by lazy { Palette(this) }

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
        endVisit()
        animator?.cancel()
        removeAnchor()
        root?.let { runCatching { wm?.removeView(it) } }
        root = null
        callback = null
        contentBuilt = false
        list = null
        refresh = null
    }

    /** Zamkniecie panelu konczy wizyte: od tej chwili liczymy „nowe” przy nastepnym otwarciu. */
    private fun endVisit() {
        if (!visitOpen) return
        visitOpen = false
        Prefs.lastSeenAt = System.currentTimeMillis()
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
        if (p > 0f && !visitOpen) {
            visitOpen = true
            Prefs.visitBaseline = Freshness.startVisit(Prefs.visitBaseline, Prefs.lastSeenAt, System.currentTimeMillis())
        } else if (p == 0f) endVisit()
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
            items = hideRead(cached)
            render()
            prefetchNext()
        } else {
            fetch(Mode.INITIAL)
        }
    }

    /**
     * Odfiltrowuje juz przeczytane artykuly, gdy uzytkownik wlaczyl „ukryj przeczytane”.
     * Historia zmienia sie bez podbijania `revision`, wiec filtrujemy przy kazdym renderze.
     */
    private fun hideRead(list: List<Card>): List<Card> {
        if (!Prefs.hideRead) return list
        val read = Prefs.readUrls()
        return if (read.isEmpty()) list else list.filter { it.url !in read }
    }

    private enum class Mode { INITIAL, REFRESH, MORE }

    /** Maks. liczba artykulow w panelu: uzytkownik moze zejsc do 20/50, domyslnie 100. */
    private fun itemCap(): Int = minOf(MAX_ITEMS, Prefs.feedLimit)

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
        }.coerceAtMost(itemCap())
        // Kolejna porcja czesto jest juz pobrana w tle - wtedy doladowanie jest natychmiastowe.
        val ready = prefetched
        if (mode == Mode.MORE && ready != null && prefetchedWanted == wanted && prefetchedRev == Prefs.revision) {
            prefetched = null
            loading = false
            applyFresh(mode, wanted, ready)
            return
        }
        thread {
            val result = runCatching { FeedRepository.load(wanted, fresh = mode == Mode.REFRESH) }
            main.post {
                loading = false
                refresh?.isRefreshing = false
                result.onSuccess { fresh ->
                    applyFresh(mode, wanted, fresh)
                }.onFailure {
                    if (items.isEmpty()) {
                        list?.addView(label(getString(R.string.toast_load_failed), 14f, pal.muted))
                    } else {
                        toast(getString(R.string.toast_offline))
                    }
                }
            }
        }
    }

    private fun applyFresh(mode: Mode, wanted: Int, raw: List<Card>) {
        val fresh = hideRead(raw)
        val known = items.map { it.id }.toSet()
        val newOnes = fresh.filter { it.id !in known }
        limit = wanted
        when (mode) {
            Mode.INITIAL -> items = fresh
            // Odswiezenie: nowe na gore, reszta jak byla.
            Mode.REFRESH -> {
                items = newOnes + items.filter { old -> fresh.any { it.id == old.id } }.ifEmpty { fresh }
                if (newOnes.isEmpty()) toast(getString(R.string.toast_no_new))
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
        prefetchNext()
    }

    /** Pobiera w tle nastepna porcje (razem z obrazkami), zeby przewiniecie na dol nie czekalo na siec. */
    private fun prefetchNext() {
        if (prefetching || exhausted || limit >= itemCap()) return
        val wanted = (limit + PAGE).coerceAtMost(itemCap())
        val rev = Prefs.revision
        if (prefetched != null && prefetchedWanted == wanted && prefetchedRev == rev) return
        prefetching = true
        val imageWidth = width - dp(24)
        val known = items.map { it.id }.toSet()
        thread {
            val result = runCatching { FeedRepository.load(wanted) }.getOrNull()
            result?.filter { it.id !in known }?.mapNotNull { it.imageUrl }?.take(8)?.forEach { ImageLoader.load(it, imageWidth) }
            main.post {
                prefetching = false
                if (result != null && rev == Prefs.revision) {
                    prefetched = result
                    prefetchedWanted = wanted
                    prefetchedRev = rev
                }
            }
        }
    }

    /** API zwraca powody po polsku; tu mapujemy je na zasoby, zeby pasowaly do jezyka telefonu. */
    private fun localizeReason(r: String): String {
        Prefs.TOPIC_RES[r.removePrefix("Lubisz: ")]?.let { if (r.startsWith("Lubisz: ")) return getString(R.string.reason_likes, getString(it)) }
        return when {
            r == "Świeże" -> getString(R.string.reason_fresh)
            r == "Popularne w Twoich źródłach" -> getString(R.string.reason_popular)
            r.startsWith("Lubisz: ") -> getString(R.string.reason_likes, r.removePrefix("Lubisz: "))
            r.startsWith("Często czytasz: ") -> getString(R.string.reason_often, r.removePrefix("Często czytasz: "))
            Regex("""Opisuje (\d+) źródeł""").matchEntire(r) != null ->
                getString(R.string.reason_covered, Regex("""\d+""").find(r)!!.value.toInt())
            else -> r
        }
    }

    /** „Także w: A, B +2” – nazwy zrodel, ktore opisaly te sama historie. */
    private fun alsoLine(c: Card): String? {
        if (c.alsoBy.isEmpty()) return null
        val shown = c.alsoBy.take(3).joinToString(", ")
        val more = c.alsoBy.size - 3
        return getString(R.string.also_in, if (more > 0) "$shown +$more" else shown)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---- widok ----

    private fun render() {
        val l = list ?: return
        while (l.childCount > 1) l.removeViewAt(1)
        val imageWidth = width - dp(24)
        val baseline = Prefs.visitBaseline
        val newCount = Freshness.countNew(items, baseline)
        if (newCount > 0) {
            l.addView(
                label(getString(R.string.new_since_visit, newCount), 13f, pal.accent).apply { setPadding(dp(20), 0, dp(16), dp(6)) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }
        items.forEach { c ->
            val isNew = Freshness.isNew(c.publishedAt, baseline)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(if (c.imageUrl != null) pal.card else pal.bg2)
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), pal.stroke)
                }
                clipToOutline = true
                outlineProvider = roundedOutline(dp(16))
                setOnClickListener { open(c.url) }
            }
            if (c.imageUrl != null) {
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(pal.stroke)
                    visibility = View.GONE
                }
                card.addView(image, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, imageWidth * 9 / 16))
                loadImage(image, c.imageUrl, imageWidth)
            }
            val text = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(14))
            }
            val sourceLine = SpannableStringBuilder(c.source.uppercase())
            if (isNew) {
                val start = sourceLine.length
                sourceLine.append("  •  ").append(getString(R.string.card_new))
                sourceLine.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, sourceLine.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            text.addView(label(sourceLine.toString(), 11f, pal.accent).apply { this.text = sourceLine })
            text.addView(label(c.title, 17f, pal.text))
            val also = alsoLine(c)
            // „Opisuje N zrodel” z serwera zastepujemy konkretna lista zrodel, gdy ja mamy.
            c.reason?.takeUnless { also != null && it.startsWith("Opisuje") }?.let { text.addView(label(localizeReason(it), 12f, pal.muted)) }
            also?.let { text.addView(label(it, 12f, pal.muted)) }
            card.addView(text)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(12), dp(6), dp(12), dp(6))
            l.addView(card, lp)
        }
    }

    private fun open(url: String) {
        if (!Settings.canDrawOverlays(this)) {
            toast(getString(R.string.toast_saw))
        }
        // Zapisujemy przed startem przegladarki, zeby artykul zniknal z listy juz przy
        // nastepnym odswiezeniu. Przy wylaczonym „ukryj przeczytane” jest to no-op.
        Prefs.markRead(url)
        FeedRepository.onArticleOpened(url)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Okno-kotwica istnieje tylko chwile wokol startu przegladarki; trwale okno nakladki psulo odblokowywanie i przelaczanie aplikacji.
        addAnchorWindow()
        main.postDelayed({
            runCatching { startActivity(intent) }.onFailure { toast(getString(R.string.toast_cant_open)) }
        }, 80)
        main.postDelayed({ removeAnchor() }, 4000)
    }

    private fun removeAnchor() {
        anchor?.let { runCatching { wm?.removeView(it) } }
        anchor = null
    }

    /**
     * Android 10+ blokuje start aktywnosci z uslugi w tle. Aplikacja z zezwoleniem SYSTEM_ALERT_WINDOW
     * moze to robic, a od Androida 15 tylko gdy ma widoczne okno nakladki, wiec na chwile dodajemy male, niewidoczne okno.
     */
    private fun addAnchorWindow() {
        if (anchor != null || !Settings.canDrawOverlays(this)) return
        val v = View(this).apply { setBackgroundColor(0x01000000) }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            1, 1, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        runCatching { wm?.addView(v, lp); anchor = v }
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
            setColorSchemeColors(pal.accent)
            setProgressBackgroundColorSchemeColor(pal.cardSolid)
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
        sb.setSpan(ForegroundColorSpan(pal.muted), name.length, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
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
                intArrayOf(pal.bg0, pal.bg1, pal.bg2),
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

    /** Material You: kolory systemowe (Android 12+), jasny i ciemny wariant; starsze wersje dostaja staly ciemny zestaw. */
    private class Palette(ctx: Context) {
        val bg0: Int
        val bg1: Int
        val bg2: Int
        val card: Int
        val cardSolid: Int
        val stroke: Int
        val text: Int
        val muted: Int
        val accent: Int

        init {
            val dark = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            if (Build.VERSION.SDK_INT >= 31) {
                fun c(id: Int) = ctx.getColor(id)
                if (dark) {
                    bg0 = c(android.R.color.system_neutral1_900)
                    bg1 = c(android.R.color.system_accent1_900)
                    bg2 = c(android.R.color.system_accent3_900)
                    cardSolid = c(android.R.color.system_neutral2_800)
                    stroke = ColorUtils.setAlphaComponent(c(android.R.color.system_neutral2_600), 0x66)
                    text = c(android.R.color.system_neutral1_50)
                    muted = c(android.R.color.system_neutral2_300)
                    accent = c(android.R.color.system_accent1_200)
                } else {
                    bg0 = c(android.R.color.system_neutral1_10)
                    bg1 = c(android.R.color.system_accent1_100)
                    bg2 = c(android.R.color.system_accent3_100)
                    cardSolid = c(android.R.color.system_neutral1_0)
                    stroke = ColorUtils.setAlphaComponent(c(android.R.color.system_neutral2_300), 0x99)
                    text = c(android.R.color.system_neutral1_900)
                    muted = c(android.R.color.system_neutral2_700)
                    accent = c(android.R.color.system_accent1_600)
                }
                card = ColorUtils.setAlphaComponent(cardSolid, if (dark) 0xCC else 0xE6)
            } else {
                bg0 = 0xFF070B18.toInt()
                bg1 = 0xFF0E1330.toInt()
                bg2 = 0xFF1A1240.toInt()
                cardSolid = 0xFF1A2140.toInt()
                card = 0xCC1A2140.toInt()
                stroke = 0x26FFFFFF
                text = Color.WHITE
                muted = 0xFFB0B7C3.toInt()
                accent = 0xFF7FB2FF.toInt()
            }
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
