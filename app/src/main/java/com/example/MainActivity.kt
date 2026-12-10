package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.navigation.SaWLimNavHost
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SaWLimTheme

class MainActivity : ComponentActivity() {

    private var externalOpenUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        val container = (application as SaWLimApp).container
        setContent {
            val themeMode by container.preferences.themeMode
                .collectAsStateWithLifecycle(initialValue = AppThemeMode.LIGHT)
            SaWLimTheme(themeMode = themeMode) {
                SaWLimNavHost(
                    container = container,
                    externalOpenUri = externalOpenUri,
                    onConsumedExternalUri = { externalOpenUri = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = runCatching {
                intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }.getOrNull()
            if (uri != null) {
                externalOpenUri = uri
            }
        }
    }
}
