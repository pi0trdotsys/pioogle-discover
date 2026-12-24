package dev.pioogle.discover

import android.animation.ValueAnimator
import android.app.Activity
import android.os.Build
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.core.view.WindowCompat

private const val ANIMATION_MS = 900L
private const val EXIT_MS = 220L

/**
 * Shows the splash screen, lets its short animation finish (0.9 s from its start at most) and fades it into the app.
 * With animations switched off in the system settings, and before Android 12, it goes away as soon as the app is ready.
 * Call it before `super.onCreate()`.
 */
fun Activity.showAppSplash() {
    installSplashScreen().setOnExitAnimationListener { splash ->
        val started = splash.iconAnimationStartMillis
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !ValueAnimator.areAnimatorsEnabled() || started <= 0) {
            remove(splash)
            return@setOnExitAnimationListener
        }
        val left = (started + ANIMATION_MS - System.currentTimeMillis()).coerceIn(0, ANIMATION_MS)
        splash.view.postDelayed({
            splash.view.animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setDuration(EXIT_MS)
                .withEndAction { remove(splash) }.start()
        }, left)
    }
}

/** Android 12 sets the colour of the system bar icons from the XML theme here. The theme picked in the app decides instead. */
private fun Activity.remove(splash: SplashScreenViewProvider) {
    val bars = WindowCompat.getInsetsController(window, window.decorView)
    val lightStatusBar = bars.isAppearanceLightStatusBars
    val lightNavigationBar = bars.isAppearanceLightNavigationBars
    splash.remove()
    bars.isAppearanceLightStatusBars = lightStatusBar
    bars.isAppearanceLightNavigationBars = lightNavigationBar
}
