package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.AppContent
import com.example.ui.theme.HuequitasTheme
import com.example.util.PromoNotificationHelper
import com.google.firebase.FirebaseApp

class MainActivity : ComponentActivity() {
    private var deepLinkHuecaId by mutableStateOf<String?>(null)
    private var openPromosTab by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        PromoNotificationHelper.ensureChannel(this)
        deepLinkHuecaId = intent?.getStringExtra(PromoNotificationHelper.EXTRA_HUECA_ID)
        openPromosTab = intent?.getBooleanExtra(PromoNotificationHelper.EXTRA_OPEN_PROMOS_TAB, false) == true
        enableEdgeToEdge()
        setContent {
            HuequitasTheme {
                AppContent(
                    initialHuecaId = deepLinkHuecaId,
                    initialOpenPromosTab = openPromosTab,
                    onConsumeInitialHuecaId = { deepLinkHuecaId = null },
                    onConsumeOpenPromosTab = { openPromosTab = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val extraId = intent.getStringExtra(PromoNotificationHelper.EXTRA_HUECA_ID)
        if (!extraId.isNullOrBlank()) {
            deepLinkHuecaId = extraId
        }
        if (intent.getBooleanExtra(PromoNotificationHelper.EXTRA_OPEN_PROMOS_TAB, false)) {
            openPromosTab = true
        }
    }
}
