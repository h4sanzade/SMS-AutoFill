package com.example.sms_autofill

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.android.gms.auth.api.phone.SmsRetriever

class SmsRetrieverBroadcastReceiver(
    private val onSmsReceived: (Intent) -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == SmsRetriever.SMS_RETRIEVED_ACTION) {
            val extras = intent.extras

            val consentIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras?.getParcelable(
                    SmsRetriever.EXTRA_CONSENT_INTENT,
                    Intent::class.java
                )
            } else {
                @Suppress("DEPRECATION")
                extras?.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT)
            }

            consentIntent?.let { onSmsReceived(it) }
        }
    }
}