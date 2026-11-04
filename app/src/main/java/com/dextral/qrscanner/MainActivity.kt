package com.dextral.qrscanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.dextral.qrscanner.ui.AppNav
import com.dextral.qrscanner.ui.theme.QRScannerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as QRScannerApp).container

        container.billingManager.start()
        // Idempotent; must also run after process death when the activity is restored.
        container.adsManager.start(this)

        setContent {
            val settings by container.settings.settings.collectAsState()
            QRScannerTheme(mode = settings.theme) {
                Surface(Modifier.fillMaxSize()) { AppNav(container) }
            }
        }
    }
}
