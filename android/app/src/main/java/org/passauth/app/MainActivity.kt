package org.passauth.app

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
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

class MainActivity : Activity(), NfcAdapter.ReaderCallback {
    private val worker = Executors.newSingleThreadExecutor()
    private val diagnosticUploader = Executors.newSingleThreadExecutor()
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

    private fun modernBackground(color: Int, radius: Float = 22f) =
        GradientDrawable().apply { setColor(color); cornerRadius = radius }

    private fun showModern(stage: String) {
        if (!BuildConfig.ENABLE_MODERN_UI) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { showModern(stage) }
            return
        }
        modernTitle?.text = when (stage) {
            "idle" -> "Подтверждение личности"
            "mrz" -> "Машиночитаемая зона"
            "mrzprocessing" -> "Обработка фотографии"
            "mrzerror" -> "Не удалось распознать"
            "nfc" -> "Чтение чипа"
            "nfcreading" -> "Чтение чипа"
            "nfcerror" -> "Чтение прервано"
            "nfcdone" -> "Чтение завершено"
            else -> "Подтверждение личности"
        }
        modernSpinner?.visibility = if (stage == "mrzprocessing" || stage == "nfcreading") View.VISIBLE else View.GONE
        modernIcon?.visibility = if (stage == "mrzprocessing" || stage == "nfcreading") View.INVISIBLE else View.VISIBLE
        modernIcon?.setImageResource(when (stage) {
            "nfcdone" -> R.drawable.passauth_success
            "mrzerror", "nfcerror" -> R.drawable.passauth_error
            "nfc" -> R.drawable.passauth_nfc
            else -> R.drawable.passauth_passport
        })
        modernMessage?.text = when (stage) {
            "idle" -> "Отсканируйте QR-код"
            "mrz" -> "Наведите камеру на паспорт"
            "mrzprocessing" -> "Обработка..."
            "mrzerror" -> "Не удалось прочитать строки"
            "nfc" -> "Приложите паспорт к телефону"
            "nfcreading" -> "Чтение паспорта..."
            "nfcerror" -> "Соединение с чипом потеряно"
            "nfcdone" -> "Данные паспорта считаны"
            else -> "Подготовьте паспорт"
        }
        modernHint?.text = when (stage) {
            "idle" -> "Отсканируйте QR-код, предоставленный службой идентификации."
            "mrz" -> "Расположите машиночитаемую зону в рамке"
            "mrzprocessing" -> "Распознаём машиночитаемую зону. Подождите."
            "mrzerror" -> "Попробуйте другое освещение"
            "nfc" -> "Удерживайте до завершения проверки. Не убирайте паспорт."
            "nfcreading" -> "Идёт чтение и проверка чипа. Не убирайте паспорт."
            "nfcerror" -> "Приложите паспорт ещё раз. Повторное фото не требуется."
            "nfcdone" -> "Чтение завершено. Результаты проверки доступны на сервере. Можно убрать паспорт."
            else -> "Понадобятся камера и NFC"
        }
        modernAction?.apply {
            visibility = if (stage == "idle" || stage == "nfc" || stage == "nfcreading" || stage == "mrzprocessing" || stage == "nfcdone") View.GONE else View.VISIBLE
            text = when (stage) {
                "mrzerror" -> "Сфотографировать повторно"
                "nfcerror" -> "Повторить чтение"
                else -> "Начать проверку"
            }
            setOnClickListener {
                if (stage == "nfcerror") showModern("nfc")
                else { showModern("mrz"); captureMrz() }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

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
            contentDescription = "Иллюстрация паспорта"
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
        layout.addView(TextView(this).apply { text = "PassAuth"; textSize = 28f; setTextColor(android.graphics.Color.rgb(23, 38, 63)); setTypeface(null, android.graphics.Typeface.BOLD) })
        layout.addView(Button(this).apply {
            text = "Scan passport machine-readable zone"
            setOnClickListener { captureMrz() }
        })
        layout.addView(Button(this).apply {
            text = "Сбросить сессию"
            setOnClickListener { resetSession() }
        })
        status = TextView(this).apply { textSize = 17f; text = "Scan the machine-readable zone before using NFC." }
        status.setPadding(0, 12, 0, 12)
        layout.addView(status)
        chipAuthenticationOidView = TextView(this).apply {
            textSize = 14f
            text = "Chip Authentication OID: ожидание чтения DG14"
            setTextColor(android.graphics.Color.rgb(44, 67, 102))
            setTextIsSelectable(true)
        }
        layout.addView(chipAuthenticationOidView)
        mrzView = TextView(this).apply { textSize = 15f; setTextIsSelectable(true) }
        layout.addView(mrzView)
        resultView = PassportResultView(this)
        layout.addView(resultView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 20; bottomMargin = 20 })
        layout.addView(Button(this).apply {
            text = "Copy diagnostic log"
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("PassAuth diagnostic log", logBuffer.toString()))
                appendLog("Log copied to clipboard.")
            }
        })
        layout.addView(Button(this).apply {
            text = "Clear log"
            setOnClickListener { logBuffer.clear(); logView.text = "" }
        })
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
            status.text = "Дождитесь завершения текущего чтения перед подключением новой сессии."
            appendLog("Ignored new session link while NFC reading is in progress.")
            return
        }
        this.sessionId = null
        showModern("idle")
        appendLog("TEST SESSION TOKEN (UUID): $sessionId")
        status.text = "Connecting to PassAuth server..."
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
                        status.text = when (code) {
                            204 -> "Connected to PassAuth session."
                            404 -> "Session not found or expired."
                            else -> "Server connection failed (HTTP $code)."
                        }
                    }
                    appendLog("Session connection HTTP $code")
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                main.post { status.text = "Cannot connect to PassAuth server." }
                appendLog("Session connection error: " + e.javaClass.simpleName)
            }
        }
    }

    private fun resetSession() {
        if (busy) {
            status.text = "Нельзя сбросить сессию во время чтения паспорта. Дождитесь завершения."
            return
        }
        appendLog("Session reset requested by operator.")
        sessionId = null
        mrz = null
        pendingPhoto?.delete()
        pendingPhoto = null
        resultView.clear()
        mrzView.text = ""
        chipAuthenticationOidView.text = "Chip Authentication OID: ожидание чтения DG14"
        status.text = "Сессия сброшена. Откройте новую ссылку с сервера для подключения."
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

    private fun describeChipAuthenticationFailure(step: String, error: Exception): String {
        val reason = error.message?.replace(Regex("[\\r\\n\\t]+"), " ")
            ?.take(500)
            ?.takeIf { it.isNotBlank() }
            ?: "No additional error message was provided."
        return "Chip Authentication failed while $step (${error.javaClass.simpleName}): $reason"
    }

    // Передаём снимок сразу после камеры, даже если NFC-чип не прочитается.
    private fun sendCameraPhoto(bitmap: Bitmap) {
        val id = sessionId ?: return
        val maxSide = maxOf(bitmap.width, bitmap.height)
        val scaled = if (maxSide > 1400) {
            val scale = 1400.0f / maxSide
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(),
                (bitmap.height * scale).toInt(), true)
        } else bitmap
        try {
            val output = ByteArrayOutputStream()
            check(scaled.compress(Bitmap.CompressFormat.JPEG, 70, output))
            val body = JSONObject()
                .put("jpeg", Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP))
                .toString()
            val connection = URL(BuildConfig.PASSAUTH_BACKEND_URL +
                "/api/sessions/$id/photo").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                appendLog("Photo transfer HTTP " + connection.responseCode)
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            appendLog("Photo transfer failed: " + e.javaClass.simpleName)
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

    private fun recognizePassauf(bitmap: Bitmap): Pair<Boolean, Int> {
        val recognizer = MrzRecognizer.open(this) ?: error("passauf OCR-B model could not initialize")
        try {
            // Search the bottom of the passport first, then the whole image.
            val startY = (bitmap.height * 0.58).toInt()
            val lower = Bitmap.createBitmap(bitmap, 0, startY, bitmap.width, bitmap.height - startY)
            val attempts = listOf(lower, bitmap)
            var found = 0
            for ((index, image) in attempts.withIndex()) {
                val lines = recognizer.recognize(image)
                appendLog("passauf OCR-B attempt=$index image=${image.width}x${image.height} lines=${lines.size}")
                // Do not write MRZ contents to diagnostics.
                found += lines.size
                val parsed = MrzParser.parse(lines.joinToString("\n"))
                if (parsed != null) {
                    appendLog("passauf machine-readable zone validation: PASS")
                    appendLog("TEST MACHINE-READABLE ZONE DATA: ${lines.joinToString(" | ")}")
                    appendLog("TEST MACHINE-READABLE ZONE fields: documentNumber=${parsed.number}, birth=${parsed.birth}, expiry=${parsed.expiry}")
                    reportStage("mrz", true, "Recognized machine-readable zone OCR lines:\n" +
                        lines.joinToString("\n").take(500) +
                        "\nDocument number: ${parsed.number}; date of birth: ${parsed.birth}; expiry date: ${parsed.expiry}.\nCheck digits validated.")
                    main.post {
                        mrz = parsed
                        mrzView.text = "Document number: ${parsed.number}\nBirth: ${parsed.birth}\nExpiry: ${parsed.expiry}"
                        status.text = "Machine-readable zone validated. Hold passport near NFC reader."
                        showModern("nfc")
                    }
                    if (image !== bitmap) image.recycle()
                    return Pair(true, lines.size)
                }
                appendLog("passauf machine-readable zone validation: FAILED (attempt=$index)")
                if (image !== bitmap) image.recycle()
            }
            reportStage("mrz", false, "Machine-readable zone could not be recognized or failed check-digit validation.")
            main.post { status.text = "Machine-readable zone not validated. Check diagnostic log."; showModern("mrzerror") }
            return Pair(false, found)
        } finally {
            recognizer.close()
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
            mrzView.text = ""
            val file = File(cacheDir, "passport-capture.jpg")
            pendingPhoto = file
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            if (BuildConfig.ENABLE_MODERN_UI) intent.setClass(this, MrzCameraActivity::class.java)
            startActivityForResult(intent, CAMERA_REQUEST)
            status.text = "Take a clear photo of the passport machine-readable zone."
        } catch (e: Throwable) {
            appendError("Camera launch", e)
            status.text = "Cannot start camera."
        }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) captureMrz()
            else status.text = "Camera permission denied. Enable it in app settings."
        }
    }
    @Deprecated("Uses camera activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != CAMERA_REQUEST) return
        if (resultCode != RESULT_OK) {
            status.text = "Photo cancelled."
            showModern("mrzerror")
            return
        }
        val file = pendingPhoto ?: return
        status.text = "Recognizing passport machine-readable zone..."
        showModern("mrzprocessing")
        worker.execute {
            try {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: error("Cannot decode camera photo")
                reportStage("photo", true, "Photo: ${bitmap.width} × ${bitmap.height} pixels. JPEG uploaded separately.")
                sendCameraPhoto(bitmap)
                val found = recognizePassauf(bitmap)
                if (!found.first) main.post { status.text = "Machine-readable zone not found. Try again."; showModern("mrzerror") }
            } catch (e: Throwable) {
                reportStage("mrz", false, "Machine-readable zone could not be recognized or failed check-digit validation.")
                appendError("Machine-readable zone recognition", e)
                main.post { status.text = "Machine-readable zone recognition failed."; showModern("mrzerror") }
            } finally { file.delete() }
        }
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
        status.text = "Reading passport..."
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
                            main.post { chipAuthenticationOidView.text = "Chip Authentication OID: ${challenge.protocolOid}" }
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
                main.post { resultView.show(document, portrait); showModern(if (chipAuthenticationVerified || chipAuthenticationUnavailable) "nfcdone" else "nfcerror") }
                main.post {
                    status.text = if (chipAuthenticationVerified)
                        "Chip Authentication verified by server."
                    else if (chipAuthenticationUnavailable) "Passport data read. Chip Authentication unavailable."
                    else "Passport data read. Chip Authentication failed."
                }
            } catch (e: Throwable) {
                reportStage("nfc", false, "Last step: $lastNfcStep\nChip reading error: ${e.javaClass.simpleName}: ${e.message ?: "no details"}")
                appendError("NFC passport read", e)
                main.post { status.text = "Verification failed. See log below."; showModern("nfcerror") }
            } finally {
                synchronized(this) { busy = false }
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        diagnosticUploader.shutdown()
        super.onDestroy()
    }
}
