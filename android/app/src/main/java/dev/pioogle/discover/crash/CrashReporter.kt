package dev.pioogle.discover.crash

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Lokalny raport awarii, bez zadnych uslug zewnetrznych: przy nieobsluzonym wyjatku zapisuje plik tekstowy w pamieci
 * aplikacji (wersja, model telefonu, stack trace – bez danych osobowych, adresow ani historii). Przy nastepnym
 * uruchomieniu ustawien uzytkownik widzi karte „Aplikacja sie zawiesila” i sam decyduje: skopiowac, udostepnic albo
 * odrzucic. Nic nie jest wysylane automatycznie.
 *
 * Instalowany w `Application.attachBaseContext`, czyli PRZED inicjalizacja dostawcow (WorkManager) – dzieki temu lapie tez
 * awarie przy samym starcie procesu.
 */
object CrashReporter {
    private const val DIR = "crashes"
    private const val KEEP = 3
    private const val MAX_TRACE_CHARS = 12_000

    fun install(context: Context, versionName: String, versionCode: Int) {
        val dir = File(context.filesDir, DIR)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                dir.mkdirs()
                val now = System.currentTimeMillis()
                File(dir, "crash-$now.txt").writeText(
                    format(versionName, versionCode, Build.VERSION.SDK_INT, "${Build.MANUFACTURER} ${Build.MODEL}", thread.name, error, now),
                )
                prune(dir)
            }
            // Zawsze oddajemy sterowanie systemowi, zeby proces zakonczyl sie tak jak bez nas.
            previous?.uncaughtException(thread, error)
        }
    }

    /** Czysta funkcja: tresc raportu, bez slow zaleznych od jezyka. Testowana bez Androida. */
    fun format(versionName: String, versionCode: Int, sdk: Int, device: String, thread: String, error: Throwable, at: Long): String {
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        val trace = sw.toString().let { if (it.length > MAX_TRACE_CHARS) it.take(MAX_TRACE_CHARS) + "\n[...]" else it }
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(at))
        return buildString {
            appendLine("Pioogle Discover $versionName ($versionCode)")
            appendLine("Android SDK $sdk, $device")
            appendLine("$date, $thread")
            appendLine()
            append(trace)
        }
    }

    private fun prune(dir: File) {
        dir.listFiles { f -> f.name.startsWith("crash-") }?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
    }

    /** Najnowszy zapisany raport albo null. */
    fun latest(context: Context): String? =
        File(context.filesDir, DIR).listFiles { f -> f.name.startsWith("crash-") }
            ?.maxByOrNull { it.name }
            ?.let { runCatching { it.readText() }.getOrNull() }

    fun clear(context: Context) {
        File(context.filesDir, DIR).listFiles()?.forEach { it.delete() }
    }
}
