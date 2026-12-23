package org.passauth.app

import android.app.Activity
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import java.nio.ByteBuffer
import org.doubango.ultimateMrz.Sdk.UltMrzSdkEngine
import org.doubango.ultimateMrz.Sdk.ULTMRZ_SDK_IMAGE_TYPE
import com.idscan.core.IdScanConfig
import com.idscan.core.IdScanProcessor
import com.idscan.core.android.createAsync
import com.idscan.core.android.process
import com.idscan.core.pipeline.ScanSide
import kotlinx.coroutines.runBlocking
import android.net.Uri
import io.lightine.tessera.mrz.camera.SavedImageMrzReader
import io.lightine.tessera.mrz.camera.SavedImageReadingAcknowledgement
import io.lightine.tessera.mrz.camera.mlKitSavedImageRecognizer
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.idscan.core.result.IdScanResult
import com.idscan.core.result.DocumentType
import com.idscan.ui.bundled.ExpectedDocument
import com.idscan.ui.bundled.IdScanContract
import com.idscan.ui.bundled.IdScanRequest
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.gmrtd.mobile.Mobile
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), NfcAdapter.ReaderCallback {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var adapter: NfcAdapter? = null
    private var busy = false
    private var mrz: MrzData? = null
    private lateinit var status: TextView
    private lateinit var mrzView: TextView
    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private val logBuffer = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                File(filesDir, "last-crash.txt").writeText(
                    "Thread: ${thread.name}\n" + Log.getStackTraceString(error)
                )
            } catch (_: Throwable) {}
            previousHandler?.uncaughtException(thread, error)
        }
        adapter = NfcAdapter.getDefaultAdapter(this)
        intent.getStringExtra("ultimate_test_file")?.let { name ->
            worker.execute {
                try {
                    val bitmap = BitmapFactory.decodeFile(File(filesDir, name).absolutePath)
                        ?: error("Cannot decode JPEG: $name")
                    val result = recognizeUltimate(bitmap)
                    Log.i("ULTIMATE_TEST", "RESULT file=$name success=${result.first} zones=${result.second}")
                } catch (e: Throwable) { Log.e("ULTIMATE_TEST", "FAILED file=$name", e) }
            }
        }
        intent.getStringExtra("tessera_test_file")?.let { name ->
            worker.execute {
                try {
                    val ack = SavedImageReadingAcknowledgement()
                    val reader = SavedImageMrzReader(
                        acknowledgement = ack,
                        recognizer = mlKitSavedImageRecognizer(ack, this@MainActivity),
                        tolerant = true,
                    )
                    try {
                        val result = runBlocking { reader.read(Uri.fromFile(File(filesDir, name))) }
                        Log.i("TESSERA_TEST", "RESULT file=$name scan=${result.scan} candidates=${result.candidates.size}")
                    } finally { reader.close() }
                } catch (e: Throwable) { Log.e("TESSERA_TEST", "FAILED file=$name", e) }
            }
        }
        intent.getStringExtra("mrz_test_file")?.let { name ->
            worker.execute {
                try {
                    val bitmap = BitmapFactory.decodeFile(File(filesDir, name).absolutePath)
                        ?: error("Cannot decode JPEG: $name")
                    Log.i("MRZ_TEST", "START file=$name size=${bitmap.width}x${bitmap.height}")
                    runBlocking {
                        val processor = IdScanProcessor.createAsync(this@MainActivity, IdScanConfig.headless())
                        try {
                            val result = processor.process(bitmap, ScanSide.BACK)
                            Log.i("MRZ_TEST", "RESULT file=$name type=${result.javaClass.simpleName} documentType=${result.documentType} country=${result.country} warnings=${result.warnings.map { it.javaClass.simpleName }}")
                            if (result is IdScanResult.Partial) Log.i("MRZ_TEST", "MISSING file=$name fields=${result.missingFields}")
                            if (result is IdScanResult.Error) Log.i("MRZ_TEST", "ERROR file=$name reason=${result.reason} stage=${result.failingStage}")
                            if (result is IdScanResult.ModelUnavailable) Log.i("MRZ_TEST", "MODEL file=$name reason=${result.reason}")
                        } finally { processor.close() }
                    }
                } catch (e: Throwable) { Log.e("MRZ_TEST", "FAILED file=$name", e) }
            }
        }
        scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 36, 32, 32)
        }
        layout.addView(TextView(this).apply { text = "PassAuth"; textSize = 24f })
        layout.addView(Button(this).apply {
            text = "Scan passport MRZ"
            setOnClickListener { captureMrz() }
        })
        status = TextView(this).apply { textSize = 17f; text = "Scan MRZ before using NFC." }
        layout.addView(status)
        mrzView = TextView(this).apply { textSize = 15f; setTextIsSelectable(true) }
        layout.addView(mrzView)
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
        File(filesDir, "last-crash.txt").takeIf { it.exists() }?.let {
            appendLog("Previous crash:\n" + it.readText())
            it.delete()
        }
        appendLog("App started. NFC available: ${adapter != null}, enabled: ${adapter?.isEnabled == true}")
        worker.execute {
            try {
                Mobile.preloadCscaCertPool()
                appendLog("CSCA certificate pool loaded.")
            } catch (e: Throwable) { appendError("CSCA initialization", e) }
        }
    }

    private fun appendLog(message: String) {
        Log.i("PassAuth", message)
        main.post {
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(Date())
            logBuffer.append(time).append("  ").append(message).append('\n')
            logView.text = logBuffer.toString()
            scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    private fun appendError(stage: String, e: Throwable) {
        Log.e("PassAuth", stage, e)
        appendLog("$stage: ${e.javaClass.simpleName}: ${e.message}\n${Log.getStackTraceString(e)}")
    }

    private fun recognizeUltimate(bitmap: Bitmap): Pair<Boolean, Int> {
        val init = UltMrzSdkEngine.init(assets)
        try {
            check(init.isOK) { "ultimateMRZ init: ${init.code()} ${init.phrase()}" }
        } finally { init.delete() }
        try {
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val buffer = ByteBuffer.allocateDirect(width * height * 4)
            for (p in pixels) {
                buffer.put(((p shr 16) and 255).toByte())
                buffer.put(((p shr 8) and 255).toByte())
                buffer.put((p and 255).toByte())
                buffer.put(((p ushr 24) and 255).toByte())
            }
            buffer.rewind()
            val result = UltMrzSdkEngine.process(
                ULTMRZ_SDK_IMAGE_TYPE.ULTMRZ_SDK_IMAGE_TYPE_RGBA32,
                buffer, width.toLong(), height.toLong()
            )
            try {
                check(result.isOK) { "ultimateMRZ process: ${result.code()} ${result.phrase()}" }
                // Do not write MRZ contents or personal data to logs.
                return Pair(result.numZones() > 0, result.numZones().toInt())
            } finally { result.delete() }
        } finally {
            val deinit = UltMrzSdkEngine.deInit()
            deinit.delete()
        }
    }
    private val scannerContract = IdScanContract()

    private fun captureMrz() {
        try {
            startActivityForResult(
                scannerContract.createIntent(this, IdScanRequest(expectedDocument = ExpectedDocument.PASSPORT)),
                MRZ_SCAN_REQUEST
            )
            status.text = "Scanning passport MRZ..."
        } catch (e: Throwable) {
            appendError("MRZ scanner launch", e)
            status.text = "Cannot start MRZ scanner."
        }
    }

    @Deprecated("Uses the SDK ActivityResultContract with the native Activity host")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != MRZ_SCAN_REQUEST) return
        mrz = null
        mrzView.text = ""
        val result = try { scannerContract.parseResult(resultCode, data) } catch (e: Throwable) {
            appendError("MRZ result parsing", e)
            status.text = "MRZ scanner returned an invalid result."
            return
        }
        if (result == null) {
            status.text = "MRZ scan cancelled or returned no result."
            appendLog("MRZ result: null; activityResultCode=$resultCode")
            return
        }
        appendLog("MRZ result: ${result.javaClass.simpleName}; documentType=${result.documentType}; country=${result.country}; warnings=${result.warnings.size}")
        if (result !is IdScanResult.Success || result.documentType != DocumentType.ICAO_TD2) {
            status.text = "MRZ scan unsuccessful: ${result.javaClass.simpleName}."
            if (result is IdScanResult.Partial) appendLog("MRZ missing fields: ${result.missingFields}")
            if (result is IdScanResult.Error) appendLog("MRZ error: ${result.reason}; stage=${result.failingStage}")
            if (result is IdScanResult.ModelUnavailable) appendLog("MRZ model unavailable: ${result.reason}")
            return
        }
        val number = result.profile.docNumber?.value?.trim()?.uppercase(Locale.ROOT)
        val birth = result.profile.dob?.value?.let(::toMrzDate)
        val expiry = result.profile.expiry?.value?.let(::toMrzDate)
        mrzView.text = "Document number: ${number ?: "?"}\nDate of birth (YYMMDD): ${birth ?: "?"}\nExpiry (YYMMDD): ${expiry ?: "?"}"
        if (number.isNullOrEmpty() || birth == null || expiry == null) {
            status.text = "MRZ fields incomplete. Please scan again."
            appendLog("MRZ fields incomplete (values shown on screen only).")
            return
        }
        mrz = MrzData(number, birth, expiry)
        status.text = "Passport MRZ ready. Hold passport near NFC reader."
        appendLog("Verified TD2 MRZ acquired. Ready for NFC.")
    }
    private fun toMrzDate(value: String): String? {
        val digits = value.filter(Char::isDigit)
        return when (digits.length) {
            8 -> digits.substring(2)
            6 -> digits
            else -> null
        }
    }

    private companion object {
        const val MRZ_SCAN_REQUEST = 701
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
            appendLog("NFC tag detected; scan MRZ first.")
            return
        }
        synchronized(this) {
            if (busy) return
            busy = true
        }
        appendLog("ISO-DEP passport detected. Starting read.")
        status.text = "Reading passport..."
        worker.execute {
            try {
                val summary = PassportNfcReader.read(
                    iso, fields.number, fields.birth, fields.expiry, ::appendLog
                )
                appendLog("Passport read completed. Summary withheld from diagnostic log.")
                main.post { status.text = "Local verification completed." }
            } catch (e: Throwable) {
                appendError("NFC passport read", e)
                main.post { status.text = "Verification failed. See log below." }
            } finally {
                synchronized(this) { busy = false }
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}



