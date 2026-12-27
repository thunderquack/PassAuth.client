package org.passauth.app

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.provider.MediaStore
import androidx.core.content.FileProvider
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.FrameLayout
import android.widget.PopupMenu
import android.view.Gravity
import android.view.View
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.net.HttpURLConnection
import java.nio.charset.StandardCharsets
import java.net.URL
import java.util.UUID
import org.json.JSONObject
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.logging.Level
import java.util.logging.Logger

private data class MrzData(val number: String, val birth: String, val expiry: String)

class MainActivity : Activity(), NfcAdapter.ReaderCallback {
    private val worker = Executors.newSingleThreadExecutor()
    private val diagnosticUploader = Executors.newSingleThreadExecutor()
    @Volatile private var operatorPollingTask: java.util.concurrent.Future<*>? = null
    private val main = Handler(Looper.getMainLooper())
    private var adapter: NfcAdapter? = null
    @Volatile private var sessionId: UUID? = null
    private var busy = false
    private var mrz: MrzData? = null
    private var pendingPhoto: File? = null
    private lateinit var status: TextView
    private lateinit var chipAuthenticationOidView: TextView
    private lateinit var resultView: PassportResultView
    private lateinit var mrzView: TextView
    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private val logBuffer = StringBuilder()

    private var modernTitle: TextView? = null
    private var modernIcon: ImageView? = null
    private var modernMessage: TextView? = null
    private var modernHint: TextView? = null
    private var modernAction: TextView? = null
    private var modernSpinner: ProgressBar? = null
    private var legacyRetryButton: Button? = null
    private var legacyScanButton: Button? = null
    private var legacyResetButton: Button? = null
    private var copyLogButton: Button? = null
    private var clearLogButton: Button? = null
    private var languageButton: TextView? = null
    private var languageCode = "en"
    private var currentModernStage = "idle"
    private var currentChipAuthenticationOid: String? = null
    private var statusStringResource = R.string.legacy_initial_status
    private var statusStringArguments: Array<out Any> = emptyArray()

    private fun modernBackground(color: Int, radius: Float = 22f) =
        GradientDrawable().apply { setColor(color); cornerRadius = radius }

    private fun showModern(stage: String) {
        currentModernStage = stage
        if (!BuildConfig.ENABLE_MODERN_UI) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { showModern(stage) }
            return
        }
        modernTitle?.setText(when (stage) {
            "start" -> R.string.modern_title_start
            "mrz" -> R.string.modern_title_mrz
            "mrzprocessing" -> R.string.modern_title_mrz_processing
            "mrzretry" -> R.string.modern_title_mrz_retry
            "mrzerror" -> R.string.modern_title_mrz_error
            "nfc", "nfcreading" -> R.string.modern_title_nfc
            "nfcerror" -> R.string.modern_title_nfc_error
            "nfcdone" -> R.string.modern_title_nfc_done
            "operatorpending" -> R.string.modern_title_operator_pending
            "operatorapproved" -> R.string.modern_title_operator_approved
            "operatorrejected" -> R.string.modern_title_operator_rejected
            "operatorunavailable" -> R.string.modern_title_operator_unavailable
            else -> R.string.modern_title_idle
        })
        val isLoading = stage == "mrzprocessing" || stage == "nfcreading"
        modernSpinner?.visibility = if (isLoading) View.VISIBLE else View.GONE
        modernIcon?.visibility = if (isLoading) View.INVISIBLE else View.VISIBLE
        modernIcon?.setImageResource(when (stage) {
            "operatorpending" -> R.drawable.passauth_waiting
            "nfcdone", "operatorapproved" -> R.drawable.passauth_success
            "mrzerror", "nfcerror", "operatorrejected", "operatorunavailable" -> R.drawable.passauth_error
            "nfc" -> R.drawable.passauth_nfc
            else -> R.drawable.passauth_passport
        })
        modernMessage?.setText(when (stage) {
            "start" -> R.string.modern_message_start
            "mrz" -> R.string.modern_message_mrz
            "mrzprocessing" -> R.string.modern_message_processing
            "mrzretry" -> R.string.modern_message_mrz_retry
            "mrzerror" -> R.string.modern_message_mrz_error
            "nfc" -> R.string.modern_message_nfc
            "nfcreading" -> R.string.modern_message_nfc_reading
            "nfcerror" -> R.string.modern_message_nfc_error
            "nfcdone" -> R.string.modern_message_nfc_done
            "operatorpending" -> R.string.modern_message_operator_pending
            "operatorapproved" -> R.string.modern_message_operator_approved
            "operatorrejected" -> R.string.modern_message_operator_rejected
            "operatorunavailable" -> R.string.modern_message_operator_unavailable
            else -> R.string.modern_message_idle
        })
        modernHint?.setText(when (stage) {
            "start" -> R.string.modern_hint_start
            "mrz" -> R.string.modern_hint_mrz
            "mrzprocessing" -> R.string.modern_hint_processing
            "mrzretry" -> R.string.modern_hint_mrz_retry
            "mrzerror" -> R.string.modern_hint_mrz_error
            "nfc" -> R.string.modern_hint_nfc
            "nfcreading" -> R.string.modern_hint_nfc_reading
            "nfcerror" -> R.string.modern_hint_nfc_error
            "nfcdone" -> R.string.modern_hint_nfc_done
            "operatorpending" -> R.string.modern_hint_operator_pending
            "operatorapproved" -> R.string.modern_hint_operator_approved
            "operatorrejected" -> R.string.modern_hint_operator_rejected
            "operatorunavailable" -> R.string.modern_hint_operator_unavailable
            else -> R.string.modern_hint_idle
        })
        modernAction?.apply {
            visibility = if (stage == "idle" || stage == "nfc" || stage == "nfcreading" || stage == "mrzprocessing" ||
                stage == "nfcdone" || stage.startsWith("operator")) View.GONE else View.VISIBLE
            setText(when (stage) {
                "mrzretry" -> R.string.action_retry
                "mrzerror" -> R.string.action_retake_photo
                "nfcerror" -> R.string.action_retry_reading
                else -> R.string.action_start_verification
            })
            setOnClickListener {
                if (stage == "mrzretry") pendingPhoto?.let(::uploadMrzPhoto)
                else if (stage == "nfcerror") showModern("nfc")
                else { showModern("mrz"); captureMrz() }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    private fun createLanguageButton(): TextView = TextView(this).apply {
        textSize = 13f
        gravity = Gravity.CENTER
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = modernBackground(Color.rgb(38, 64, 100), dp(9).toFloat())
        isClickable = true
        isFocusable = true
        languageButton = this
        updateLanguageButton()
        setOnClickListener {
            val languageResources = listOf(
                R.string.language_english,
                R.string.language_russian,
                R.string.language_german,
                R.string.language_kazakh
            )
            val popup = PopupMenu(this@MainActivity, this)
            languageResources.forEachIndexed { index, resource ->
                popup.menu.add(0, index, index, getString(resource))
            }
            popup.setOnMenuItemClickListener { item ->
                val code = AppLanguage.supportedCodes.getOrNull(item.itemId)
                if (code != null) changeLanguage(code)
                code != null
            }
            popup.show()
        }
    }

    private fun updateLanguageButton() {
        languageButton?.apply {
            text = languageCode.uppercase(Locale.ROOT)
            contentDescription = getString(R.string.language_change)
        }
    }

    private fun changeLanguage(code: String) {
        if (code == languageCode) return
        AppLanguage.saveLanguage(this, code)
        AppLanguage.applyTo(this, code)
        languageCode = code
        refreshLocalizedUi()
    }

    private fun refreshLocalizedUi() {
        updateLanguageButton()
        if (BuildConfig.ENABLE_MODERN_UI) showModern(currentModernStage)
        legacyScanButton?.setText(R.string.legacy_scan)
        legacyRetryButton?.setText(R.string.legacy_retry)
        legacyResetButton?.setText(R.string.legacy_reset_session)
        copyLogButton?.setText(R.string.copy_diagnostic_log)
        clearLogButton?.setText(R.string.clear_log)
        renderStatus()
        renderChipAuthenticationOid()
        renderMrzValues()
        if (::resultView.isInitialized) resultView.refreshLocalizedText()
    }

    private fun setStatus(resource: Int, vararg arguments: Any) {
        statusStringResource = resource
        statusStringArguments = arguments
        renderStatus()
    }

    private fun renderStatus() {
        if (::status.isInitialized) status.text = getString(statusStringResource, *statusStringArguments)
    }

    private fun setChipAuthenticationOid(oid: String?) {
        currentChipAuthenticationOid = oid
        renderChipAuthenticationOid()
    }

    private fun renderChipAuthenticationOid() {
        if (!::chipAuthenticationOidView.isInitialized) return
        chipAuthenticationOidView.text = currentChipAuthenticationOid?.let {
            getString(R.string.chip_oid_value, it)
        } ?: getString(R.string.chip_oid_pending)
    }

    private fun renderMrzValues() {
        if (!::mrzView.isInitialized) return
        mrzView.text = mrz?.let {
            getString(R.string.mrz_values, it.number, it.birth, it.expiry)
        } ?: ""
    }

    private fun installModernUi() {
        window.statusBarColor = Color.rgb(16,43,82)
        window.navigationBarColor = Color.rgb(248,250,253)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(248,250,253))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24),dp(17),dp(24),dp(21))
            setBackgroundColor(Color.rgb(16,43,82))
        }
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brand.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_passauth)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(42),dp(48)))
        brand.addView(TextView(this).apply {
            text = "PassAuth"
            textSize = 23f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        }, LinearLayout.LayoutParams(-2,-2).apply { leftMargin = dp(12) })
        brand.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        brand.addView(createLanguageButton())
        header.addView(brand)
        modernTitle = TextView(this).apply {
            textSize = 19f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(0,dp(22),0,0)
        }
        header.addView(modernTitle)
        root.addView(header)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16),dp(18),dp(16),dp(24))
            background = modernBackground(Color.WHITE,dp(20).toFloat())
            elevation = dp(2).toFloat()
        }
        modernIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.passport_illustration)
        }
        val illustration = FrameLayout(this)
        illustration.addView(modernIcon, FrameLayout.LayoutParams(-1,-1))
        modernSpinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.rgb(20,100,172))
            visibility = View.GONE
        }
        illustration.addView(modernSpinner, FrameLayout.LayoutParams(dp(76),dp(76),Gravity.CENTER))
        card.addView(illustration, LinearLayout.LayoutParams(dp(176),dp(176)))
        modernMessage = TextView(this).apply {
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(21,46,80))
            gravity = Gravity.CENTER
            setPadding(0,dp(20),0,dp(8))
        }
        card.addView(modernMessage)
        modernHint = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(101,117,138))
            gravity = Gravity.CENTER
        }
        card.addView(modernHint)
        root.addView(card, LinearLayout.LayoutParams(-1,dp(306)).apply {
            setMargins(dp(20),dp(24),dp(20),0)
        })
        root.addView(View(this), LinearLayout.LayoutParams(1,0,1f))

        modernAction = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = modernBackground(Color.rgb(20,100,172),dp(14).toFloat())
            isClickable = true
            isFocusable = true
            elevation = dp(3).toFloat()
        }
        root.addView(modernAction, LinearLayout.LayoutParams(-1,dp(54)).apply {
            setMargins(dp(20),dp(12),dp(20),dp(24))
        })
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        showModern("idle")
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        languageCode = AppLanguage.resolve(
            AppLanguage.savedLanguage(this),
            resources.configuration.locales[0].toLanguageTag()
        )
        if (!BuildConfig.ENABLE_DIAGNOSTIC_LOGGING)
            Logger.getLogger("org.jmrtd").level = Level.OFF
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            if (BuildConfig.ENABLE_DIAGNOSTIC_LOGGING) {
                try {
                    File(filesDir, "last-crash.txt").writeText(
                        "Thread: ${thread.name}\n" + Log.getStackTraceString(error)
                    )
                } catch (_: Throwable) {}
            }
            previousHandler?.uncaughtException(thread, error)
        }
        adapter = NfcAdapter.getDefaultAdapter(this)
        scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(246, 248, 252))
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val safeInsets = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                view.setPadding(safeInsets.left, safeInsets.top, safeInsets.right, safeInsets.bottom)
                insets
            }
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 36, 32, 32)
        }
        layout.setBackgroundColor(android.graphics.Color.rgb(246, 248, 252))
        val legacyHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        legacyHeader.addView(TextView(this).apply {
            text = "PassAuth"
            textSize = 28f
            setTextColor(Color.rgb(23, 38, 63))
            setTypeface(null, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        legacyHeader.addView(createLanguageButton())
        layout.addView(legacyHeader)
        legacyScanButton = Button(this).apply {
            setText(R.string.legacy_scan)
            setOnClickListener { captureMrz() }
        }
        layout.addView(legacyScanButton)
        legacyRetryButton = Button(this).apply {
            setText(R.string.legacy_retry)
            visibility = View.GONE
            setOnClickListener { pendingPhoto?.let(::uploadMrzPhoto) }
        }
        layout.addView(legacyRetryButton)
        legacyResetButton = Button(this).apply {
            setText(R.string.legacy_reset_session)
            setOnClickListener { resetSession() }
        }
        layout.addView(legacyResetButton)
        status = TextView(this).apply { textSize = 17f }
        setStatus(R.string.legacy_initial_status)
        status.setPadding(0, 12, 0, 12)
        layout.addView(status)
        chipAuthenticationOidView = TextView(this).apply {
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(44, 67, 102))
            setTextIsSelectable(true)
        }
        renderChipAuthenticationOid()
        layout.addView(chipAuthenticationOidView)
        mrzView = TextView(this).apply { textSize = 15f; setTextIsSelectable(true) }
        layout.addView(mrzView)
        resultView = PassportResultView(this)
        layout.addView(resultView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 20; bottomMargin = 20 })
        copyLogButton = Button(this).apply {
            setText(R.string.copy_diagnostic_log)
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("PassAuth diagnostic log", logBuffer.toString()))
                appendLog("Log copied to clipboard.")
            }
        }
        layout.addView(copyLogButton)
        clearLogButton = Button(this).apply {
            setText(R.string.clear_log)
            setOnClickListener { logBuffer.clear(); logView.text = "" }
        }
        layout.addView(clearLogButton)
        logView = TextView(this).apply { textSize = 12f; setTextIsSelectable(true) }
        layout.addView(logView)
        scroll.addView(layout)
        setContentView(scroll)
        if (BuildConfig.ENABLE_MODERN_UI) installModernUi()
        ViewCompat.requestApplyInsets(scroll)
        File(filesDir, "last-crash.txt").takeIf { it.exists() }?.let {
            appendLog("Previous crash:\n" + it.readText())
            it.delete()
        }
        handleLaunchIntent(intent)
        appendLog("App started. NFC available: ${adapter != null}, enabled: ${adapter?.isEnabled == true}")

    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ViewCompat.requestApplyInsets(window.decorView)
    }

    private fun handleLaunchIntent(launchIntent: Intent?) {
        val uri = launchIntent?.data ?: return
        if (uri.scheme != "passauth" || uri.host != "scan") return
        val sessionId = try {
            UUID.fromString(uri.getQueryParameter("session") ?: "")
        } catch (_: IllegalArgumentException) {
            appendLog("Invalid session identifier.")
            return
        }
        if (busy) {
            setStatus(R.string.session_busy)
            appendLog("Ignored new session link while NFC reading is in progress.")
            return
        }
        stopOperatorPolling()
        this.sessionId = null
        showModern("idle")
        appendLog("TEST SESSION TOKEN (UUID): $sessionId")
        setStatus(R.string.connecting)
        worker.execute {
            try {
                val url = URL(BuildConfig.PASSAUTH_BACKEND_URL +
                    "/api/sessions/$sessionId/connect")
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 10000
                    connection.readTimeout = 10000
                    connection.instanceFollowRedirects = false
                    val code = connection.responseCode
                    main.post {
                        if (code == 204) {
                            this.sessionId = sessionId
                            showModern("start")
                        } else {
                            showModern("idle")
                        }
                        when (code) {
                            204 -> setStatus(R.string.connected)
                            404 -> setStatus(R.string.session_not_found)
                            else -> setStatus(R.string.server_http_failure, code)
                        }
                    }
                    appendLog("Session connection HTTP $code")
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                main.post { setStatus(R.string.cannot_connect) }
                appendLog("Session connection error: " + e.javaClass.simpleName)
            }
        }
    }

    private fun resetSession() {
        if (busy) {
            setStatus(R.string.reset_busy)
            return
        }
        stopOperatorPolling()
        appendLog("Session reset requested by operator.")
        sessionId = null
        mrz = null
        pendingPhoto?.delete()
        pendingPhoto = null
        resultView.clear()
        renderMrzValues()
        setChipAuthenticationOid(null)
        setStatus(R.string.session_reset)
        showModern("idle")
    }
    private fun reportStage(stage: String, successful: Boolean, details: String? = null) {
        val id = sessionId ?: return
        val body = JSONObject().put("status", if (successful) "ok" else "error")
            .put("details", if (BuildConfig.ENABLE_DIAGNOSTIC_LOGGING) details?.take(1400) else null).toString()
        // Network requests run on the existing background worker.
        try {
            val connection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
                "/api/sessions/$id/stages/$stage").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                appendLog("Stage $stage HTTP " + connection.responseCode)
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            appendLog("Stage $stage upload failed: " + e.javaClass.simpleName)
        }
    }

    private fun stopOperatorPolling() {
        operatorPollingTask?.cancel(true)
        operatorPollingTask = null
    }

    private fun waitForOperatorDecision(id: UUID) {
        if (sessionId != id) return
        main.post { if (sessionId == id) showModern("operatorpending") }
        var connectionFailureLogged = false
        while (sessionId == id && !Thread.currentThread().isInterrupted) {
            try {
                when (fetchOperatorDecision(id)) {
                    "pending" -> Thread.sleep(2000)
                    "approved" -> {
                        main.post { if (sessionId == id) showModern("operatorapproved") }
                        return
                    }
                    "rejected" -> {
                        main.post { if (sessionId == id) showModern("operatorrejected") }
                        return
                    }
                    "unavailable" -> {
                        main.post { if (sessionId == id) showModern("operatorunavailable") }
                        return
                    }
                    else -> throw IllegalStateException("The server returned an unknown operator decision.")
                }
                connectionFailureLogged = false
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            } catch (e: Exception) {
                if (!connectionFailureLogged) {
                    appendLog("Operator decision check failed: " + e.javaClass.simpleName)
                    connectionFailureLogged = true
                }
                try {
                    Thread.sleep(2500)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            }
        }
    }

    private fun fetchOperatorDecision(id: UUID): String {
        val connection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
            "/api/sessions/$id/operator-decision").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            val code = connection.responseCode
            if (code == 404) return "unavailable"
            if (code != 200) throw java.io.IOException("Operator decision HTTP $code")
            val response = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            return JSONObject(response).getString("status")
        } finally {
            connection.disconnect()
        }
    }

    private fun describeChipAuthenticationFailure(step: String, error: Exception): String {
        val reasons = generateSequence<Throwable>(error) { it.cause }
            .take(8)
            .map { cause ->
                val message = cause.message?.replace(Regex("[\\r\\n\\t]+"), " ")
                    ?.take(350)
                    ?.takeIf { it.isNotBlank() }
                if (message == null) cause.javaClass.simpleName else "${cause.javaClass.simpleName}: $message"
            }
            .toList()
        val reason = reasons.joinToString(" <- ").ifBlank { "No additional error message was provided." }.take(1000)
        return "Chip Authentication failed while $step (${error.javaClass.simpleName}): $reason"
    }

    // Передаём снимок сразу после камеры, даже если NFC-чип не прочитается.
    private fun sendCameraPhoto(bitmap: Bitmap): MrzData? {
        val id = sessionId ?: throw IllegalStateException("Verification session is unavailable.")
        val maxSide = maxOf(bitmap.width, bitmap.height)
        val scaled = if (maxSide > 1400) {
            val scale = 1400.0f / maxSide
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(),
                (bitmap.height * scale).toInt(), true)
        } else bitmap
        try {
            val output = ByteArrayOutputStream()
            check(scaled.compress(Bitmap.CompressFormat.JPEG, 70, output))
            val connection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
                "/api/sessions/$id/photo").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 90000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val body = JSONObject().put("jpeg", Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP))
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                appendLog("Photo and MRZ recognition HTTP $code")
                if (code == 422) return null
                if (code != HttpURLConnection.HTTP_OK) throw java.io.IOException("Recognition request failed with HTTP $code.")
                val response = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                return MrzData(response.getString("number"), response.getString("birth"), response.getString("expiry"))
            } finally {
                connection.disconnect()
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }
    private fun appendLog(message: String) {
        if (!BuildConfig.ENABLE_DIAGNOSTIC_LOGGING) return
        val line = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(Date()) + "  " + message
        Log.i("PassAuth", line)
        main.post {
            logBuffer.append(line).append('\n')
            logView.text = logBuffer.toString()

        }
        val id = sessionId
        if (BuildConfig.ENABLE_DIAGNOSTIC_LOGGING && id != null) {
            diagnosticUploader.execute {
                try {
                    val body = JSONObject().put("message", line).toString()
                    val connection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
                        "/api/sessions/$id/log").openConnection() as HttpURLConnection
                    try {
                        connection.requestMethod = "POST"
                        connection.connectTimeout = 5000
                        connection.readTimeout = 5000
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                        connection.responseCode
                    } finally {
                        connection.disconnect()
                    }
                } catch (_: Exception) {
                    // Avoid recursively logging a failure to upload the diagnostic log.
                }
            }
        }
    }

    private fun appendBinaryLog(label: String, bytes: ByteArray) {
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val chunks = encoded.chunked(1200)
        appendLog("$label: ${bytes.size} bytes, Base64 follows in ${chunks.size} chunks")
        chunks.forEachIndexed { index, chunk -> appendLog("$label [${index + 1}/${chunks.size}]: $chunk") }
    }

    private fun appendError(stage: String, e: Throwable) {
        if (BuildConfig.ENABLE_DIAGNOSTIC_LOGGING)
            Log.e("PassAuth", stage + ": " + Log.getStackTraceString(e))
        appendLog(stage + ": " + e.javaClass.simpleName)
    }

    private fun uploadMrzPhoto(file: File) {
        legacyRetryButton?.visibility = View.GONE
        setStatus(R.string.photo_processing)
        showModern("mrzprocessing")
        worker.execute {
            var bitmap: Bitmap? = null
            try {
                bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: error("Cannot decode camera photo")
                val parsed = sendCameraPhoto(bitmap)
                if (parsed == null) {
                    file.delete()
                    if (pendingPhoto == file) pendingPhoto = null
                    main.post { legacyRetryButton?.visibility = View.GONE; setStatus(R.string.mrz_not_recognized); showModern("mrzerror") }
                } else {
                    file.delete()
                    if (pendingPhoto == file) pendingPhoto = null
                    main.post {
                        legacyRetryButton?.visibility = View.GONE
                        mrz = parsed
                        renderMrzValues()
                        setStatus(R.string.mrz_verified)
                        showModern("nfc")
                    }
                }
            } catch (e: Exception) {
                appendLog("Photo recognition request failed: " + e.javaClass.simpleName)
                main.post { legacyRetryButton?.visibility = View.VISIBLE; setStatus(R.string.photo_retry_send); showModern("mrzretry") }
            } finally {
                bitmap?.recycle()
            }
        }
    }
    private fun captureMrz() {
        if (BuildConfig.ENABLE_MODERN_UI && sessionId == null) {
            showModern("idle")
            return
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION_REQUEST)
            return
        }
        try {
            mrz = null
            resultView.clear()
            renderMrzValues()
            pendingPhoto?.delete()
            val file = File(cacheDir, "passport-capture.jpg")
            pendingPhoto = file
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            if (BuildConfig.ENABLE_MODERN_UI) intent.setClass(this, MrzCameraActivity::class.java)
            startActivityForResult(intent, CAMERA_REQUEST)
            setStatus(R.string.take_clear_photo)
        } catch (e: Throwable) {
            appendError("Camera launch", e)
            setStatus(R.string.cannot_start_camera)
        }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) captureMrz()
            else setStatus(R.string.camera_permission_denied)
        }
    }
    @Deprecated("Uses camera activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != CAMERA_REQUEST) return
        if (resultCode != RESULT_OK) {
            setStatus(R.string.photo_cancelled)
            showModern("mrzerror")
            return
        }
        val file = pendingPhoto ?: return
        uploadMrzPhoto(file)
    }
    private companion object {
        const val CAMERA_REQUEST = 702
        const val CAMERA_PERMISSION_REQUEST = 703
    }
    override fun onResume() {
        super.onResume()
        try {
            adapter?.enableReaderMode(this, this,
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
        } catch (e: Throwable) { appendError("NFC reader mode", e) }
    }

    override fun onPause() {
        adapter?.disableReaderMode(this)
        super.onPause()
    }

    override fun onTagDiscovered(tag: Tag) {
        val iso = IsoDep.get(tag) ?: return
        main.post { handleTag(iso) }
    }

    private fun handleTag(iso: IsoDep) {
        val fields = mrz
        if (fields == null) {
            appendLog("NFC tag detected; scan the machine-readable zone first.")
            return
        }
        synchronized(this) {
            if (busy) return
            busy = true
        }
        appendLog("ISO-DEP passport detected. Starting read.")
        setStatus(R.string.reading_passport)
        showModern("nfcreading")
        worker.execute {
            var lastNfcStep = "Initializing NFC"
            try {
                var portrait: Bitmap? = null
                var chipAuthenticationVerified = false
                var chipAuthenticationUnavailable = false
                val document = PassportNfcReader.read(
                    iso, fields.number, fields.birth, fields.expiry, { step ->
                        lastNfcStep = step
                        appendLog(step)
                    }, { service, readDocument ->
                        reportStage("nfc", true,
                            "DG1, DG2 and EF.SOD read successfully. Protocol: ${readDocument.accessProtocol}.")
                        appendLog("NFC session retained for server-driven Chip Authentication.")
                        appendLog("TEST PASSPORT DATA fields: ${readDocument.fields.joinToString("; ") { "${it.first}=${it.second}" }}")
                        readDocument.rawFiles.toSortedMap().forEach { (name, bytes) -> appendBinaryLog("TEST PASSPORT FILE $name", bytes) }
                        readDocument.photo?.let { appendBinaryLog("TEST PASSPORT PORTRAIT ${readDocument.photoMime}", it) }
                        appendLog("TEST SESSION TOKEN (UUID): ${sessionId ?: "unavailable"}")
                        portrait = try {
                            PassportImageDecoder.decode(readDocument)
                        } catch (e: Exception) {
                            appendLog("Portrait decoding failed: " + e.javaClass.simpleName)
                            null
                        }

                        val currentSession = sessionId
                        val decodedPortrait = portrait
                        if (currentSession == null || decodedPortrait == null) {
                            reportStage("received", false, "Passport data could not be uploaded.")
                            appendLog("Passport data upload skipped because session or portrait is unavailable.")
                            return@read
                        }

                        try {
                            val code = PassportUploader.send(currentSession, readDocument, decodedPortrait)
                            appendLog("Passport transfer HTTP $code")
                            if (code != 204) {
                                reportStage("received", false, "Server rejected passport data (HTTP $code).")
                                return@read
                            }
                        } catch (e: Exception) {
                            appendLog("Passport transfer error: " + e.javaClass.simpleName)
                            reportStage("received", false, "Failed to process or upload NFC data.")
                            return@read
                        }

                        if (!readDocument.chipAuthenticationAvailable) {
                            chipAuthenticationUnavailable = true
                            appendLog("Chip Authentication unavailable: DG14 does not contain a supported Chip Authentication protocol. NFC read succeeded.")
                            return@read
                        }

                        var chipAuthenticationStep = "requesting the server challenge"
                        try {
                            val challenge = ChipAuthenticationClient.begin(currentSession)
                            main.post { setChipAuthenticationOid(challenge.protocolOid) }
                            appendLog("TEST Chip Authentication protocol OID=${challenge.protocolOid}, keyId=${challenge.keyId}")
                            appendLog("TEST terminal ephemeral public key (Base64): ${challenge.terminalPublicKey}")
                            chipAuthenticationStep = "sending the server challenge to the chip"
                            ChipAuthenticationClient.sendToChip(service, readDocument, challenge, ::appendLog)
                            chipAuthenticationStep = "requesting the server Secure Messaging probe"
                            val probeApdu = ChipAuthenticationClient.requestProbe(currentSession)
                            appendLog("TEST Server Secure Messaging probe APDU=${probeApdu.joinToString("") { "%02X".format(it) }}")
                            chipAuthenticationStep = "sending the probe to the chip and returning its response"
                            val responseApdu = iso.transceive(probeApdu)
                            appendLog("TEST Chip Secure Messaging response APDU=${responseApdu.joinToString("") { "%02X".format(it) }}")
                            chipAuthenticationStep = "submitting the chip response to the server for MAC verification"
                            ChipAuthenticationClient.submitResponse(currentSession, responseApdu)
                            chipAuthenticationVerified = true
                            reportStage("chip_authentication_challenge", true,
                                "The chip response to the server's one-time Secure Messaging probe was authenticated.")
                            appendLog("Chip Authentication succeeded: server authenticated the Secure Messaging response.")
                        } catch (e: Exception) {
                            val detail = describeChipAuthenticationFailure(chipAuthenticationStep, e)
                            reportStage("chip_authentication_challenge", false, detail)
                            appendLog(detail)
                        }
                    }
                )
                appendLog("Passport read completed. Chip Authentication verified=$chipAuthenticationVerified")
                val operatorSessionId = sessionId.takeIf { chipAuthenticationVerified || chipAuthenticationUnavailable }
                main.post {
                    resultView.show(document, portrait)
                    showModern(if (operatorSessionId != null) "operatorpending" else "nfcerror")
                }
                main.post {
                    when {
                        chipAuthenticationVerified -> setStatus(R.string.chip_auth_verified)
                        chipAuthenticationUnavailable -> setStatus(R.string.chip_auth_unavailable)
                        else -> setStatus(R.string.chip_auth_failed)
                    }
                }
                if (operatorSessionId != null) {
                    operatorPollingTask = worker.submit { waitForOperatorDecision(operatorSessionId) }
                }
            } catch (e: Throwable) {
                reportStage("nfc", false, "Last step: $lastNfcStep\nChip reading error: ${e.javaClass.simpleName}: ${e.message ?: "no details"}")
                appendError("NFC passport read", e)
                main.post { setStatus(R.string.verification_failed); showModern("nfcerror") }
            } finally {
                synchronized(this) { busy = false }
            }
        }
    }

    override fun onDestroy() {
        stopOperatorPolling()
        worker.shutdown()
        diagnosticUploader.shutdown()
        super.onDestroy()
    }
}
