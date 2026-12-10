package dev.pioogle.discover

import android.app.Application
import android.content.Context
import dev.pioogle.discover.crash.CrashReporter

class PioogleApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Przed dostawcami (WorkManager startuje w ContentProviderze), zeby zlapac tez awarie przy starcie procesu.
        CrashReporter.install(this, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
    }
}
