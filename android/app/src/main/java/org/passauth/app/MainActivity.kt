package org.passauth.app

import android.app.Activity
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
        scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 36, 32, 32)
        }
        layout.addView(TextView(this).apply { text = "PassAuth"; textSize = 24f })
        layout.addView(Button(this).apply {
            text = "Scan MRZ (not yet available)"
            setOnClickListener { captureMrz() }
        })
        status = TextView(this).apply { textSize = 17f; text = "Scan MRZ before using NFC." }
        layout.addView(status)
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

    private fun captureMrz() {
        status.text = "MRZ scanner is not implemented yet."
        appendLog("MRZ scanning is unavailable until the new scanner is integrated.")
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
