package org.passauth.app

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.gmrtd.mobile.Mobile
import java.util.concurrent.Executors

class MainActivity : Activity(), NfcAdapter.ReaderCallback {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var adapter: NfcAdapter? = null
    private var busy = false
    private lateinit var number: EditText
    private lateinit var birth: EditText
    private lateinit var expiry: EditText
    private lateinit var status: TextView
    private lateinit var result: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = NfcAdapter.getDefaultAdapter(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }
        layout.addView(TextView(this).apply { text = "PassAuth NFC"; textSize = 24f })
        layout.addView(TextView(this).apply {
            text = "Session: " + (intent?.data?.getQueryParameter("session") ?: "none")
        })
        fun input(hintText: String, max: Int): EditText = EditText(this).apply {
            hint = hintText
            filters = arrayOf(InputFilter.LengthFilter(max))
            isSingleLine = true
            layout.addView(this)
        }
        number = input("MRZ document number", 16)
        birth = input("Birth YYMMDD", 6)
        expiry = input("Expiry YYMMDD", 6)
        status = TextView(this).apply {
            text = "Enter MRZ fields, then hold the passport against NFC."
            textSize = 17f
        }
        layout.addView(status)
        result = TextView(this).apply { setTextIsSelectable(true) }
        layout.addView(result)
        setContentView(ScrollView(this).apply { addView(layout) })
        if (adapter == null) show("NFC unavailable")
        else if (adapter?.isEnabled != true) show("Enable NFC in settings")
        worker.execute {
            try { Mobile.preloadCscaCertPool() }
            catch (e: Exception) { show("CSCA initialization failed: ${e.message}") }
        }
    }

    override fun onResume() {
        super.onResume()
        adapter?.enableReaderMode(this, this,
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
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
        val doc = number.text.toString().trim().uppercase()
        val dob = birth.text.toString().trim()
        val exp = expiry.text.toString().trim()
        if (!Regex("[A-Z0-9<]{1,16}").matches(doc) ||
            !Regex("[0-9]{6}").matches(dob) || !Regex("[0-9]{6}").matches(exp)) {
            show("Enter valid MRZ fields before scanning.")
            return
        }
        synchronized(this) {
            if (busy) return
            busy = true
        }
        show("Reading passport...")
        worker.execute {
            try {
                val summary = PassportNfcReader.read(iso, doc, dob, exp, ::show)
                main.post {
                    status.text = "Local verification completed. See summary."
                    result.text = summary
                }
            } catch (e: Exception) {
                show("Verification failed: ${e.message}")
            } finally {
                synchronized(this) { busy = false }
            }
        }
    }

    private fun show(message: String) {
        main.post { status.text = message }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
