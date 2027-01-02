package com.sumitujjwal.kosh

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.sumitujjwal.kosh.ui.KoshRoot
import com.sumitujjwal.kosh.ui.theme.KoshTheme
import com.sumitujjwal.kosh.ui.theme.ThemePreference
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openReview = intent?.hasExtra(EXTRA_OPEN_REVIEW) == true
        val app = application as KoshApp
        setContent {
            val preference by app.settings.themePreference.collectAsState()
            val darkTheme = when (preference) {
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }
            KoshTheme(darkTheme = darkTheme) {
                KoshRoot(openReview = openReview)
            }
        }
        maybeInitialBackfill()
    }

    /** First launch: backfill the configured number of days (default 30) of SMS once permission is available. */
    private fun maybeInitialBackfill() {
        val app = application as KoshApp
        if (app.settings.initialBackfillDone) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        app.appScope.launch {
            val summary = com.sumitujjwal.kosh.ingest.SmsBackfill(app, app.repository).run(app.settings.backfillDays.value)
            app.settings.lastBackfillSummary = summary.describe()
            if (summary.error == null) app.settings.initialBackfillDone = true
        }
    }

    override fun onResume() {
        super.onResume()
        maybeInitialBackfill()
    }

    companion object {
        const val EXTRA_OPEN_REVIEW = "open_review"
    }
}
