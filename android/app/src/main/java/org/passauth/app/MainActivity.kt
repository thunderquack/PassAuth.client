package org.passauth.app

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sessionId = intent?.data
            ?.takeIf { it.scheme == "passauth" && it.host == "scan" }
            ?.getQueryParameter("session")
            ?.takeIf { it.matches(Regex("[0-9a-f]{32}")) }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 64, 36, 36)
        }
        layout.addView(TextView(this).apply {
            textSize = 24f
            text = "PassAuth"
        })
        layout.addView(TextView(this).apply {
            textSize = 16f
            text = if (sessionId != null) {
                "Session: $sessionId\n\nPassport scanning is not implemented yet. No verification result was produced."
            } else {
                "Open PassAuth from the Telegram Mini App to begin. Passport scanning is not implemented yet."
            }
        })
        setContentView(layout)
    }
}
