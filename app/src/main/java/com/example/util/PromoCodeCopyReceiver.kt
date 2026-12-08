package com.example.util

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

fun copyPromoCodeToClipboard(context: Context, rawCode: String) {
    val cleanCode = rawCode.trim()
    if (cleanCode.isEmpty()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Código promocional", cleanCode))
    Toast.makeText(
        context,
        "Código $cleanCode copiado",
        Toast.LENGTH_SHORT
    ).show()
}

class PromoCodeCopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val code = intent?.getStringExtra(EXTRA_PROMO_CODE)?.trim().orEmpty()
        if (code.isNotEmpty()) {
            copyPromoCodeToClipboard(context, code)
        }
    }

    companion object {
        const val ACTION_COPY_PROMO_CODE = "com.example.action.COPY_PROMO_CODE"
        const val EXTRA_PROMO_CODE = "extra_promo_code"
    }
}
