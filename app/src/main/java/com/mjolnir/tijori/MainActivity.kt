package com.mjolnir.tijori

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.mjolnir.tijori.security.SecurityPrefs
import com.mjolnir.tijori.ui.AppRoot
import com.mjolnir.tijori.ui.theme.TijoriTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Single-activity app. Extends FragmentActivity (a ComponentActivity subclass) because
 * BiometricPrompt needs one.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject lateinit var securityPrefs: SecurityPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen() // must be before super.onCreate
        super.onCreate(savedInstanceState)

        // FLAG_SECURE blocks screenshots/recording and blanks the recents preview.
        // Follows the Settings toggle live.
        lifecycleScope.launch {
            securityPrefs.blockScreenshots.collect { block ->
                if (block) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        enableEdgeToEdge()
        setContent {
            TijoriTheme { AppRoot() }
        }
    }
}
