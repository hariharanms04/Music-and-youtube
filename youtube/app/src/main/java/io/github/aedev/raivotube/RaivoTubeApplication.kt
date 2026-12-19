package io.github.aedev.raivotube

import android.app.Application
import android.content.Context
import dagger.hilt.android.HiltAndroidApp
import io.github.aedev.raivotube.innertube.YouTube
import io.github.aedev.raivotube.innertube.models.YouTubeLocale
import io.github.aedev.raivotube.utils.cipher.CipherDeobfuscator
import io.github.aedev.raivotube.utils.cipher.PipePipeNsigDecoder
import java.util.Locale

@HiltAndroidApp
class RaivoTubeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        CipherDeobfuscator.initialize(applicationContext)
        PipePipeNsigDecoder.initialize(applicationContext)

        val defaultLocale = Locale.getDefault()
        YouTube.locale = YouTubeLocale(
            gl = defaultLocale.country.ifBlank { "US" },
            hl = defaultLocale.toLanguageTag().ifBlank { "en" },
        )
    }

    companion object {
        @Volatile
        lateinit var appContext: Context
            private set
    }
}
