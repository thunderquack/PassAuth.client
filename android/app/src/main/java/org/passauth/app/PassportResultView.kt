package org.passauth.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

internal class PassportResultView(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val photo = ImageView(context)
    private val photoNote = TextView(context)
    private val rows = LinearLayout(context)
    private val protocol = TextView(context)
    private var currentDocument: PassportDocument? = null
    private var currentBitmap: Bitmap? = null

    private fun dp(value: Int) = (value * density).toInt()
    private fun background(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }
    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(context).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    init {
        orientation = VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = background(Color.WHITE, 18)
        elevation = dp(2).toFloat()
        visibility = View.GONE

        addView(text(context.getString(R.string.passport_data), 12f, Color.rgb(67, 87, 115), true))
        addView(text(context.getString(R.string.read_from_chip), 21f, Color.rgb(23, 38, 63), true).apply {
            setPadding(0, dp(5), 0, dp(12))
        })
        photo.layoutParams = LayoutParams(dp(190), dp(230)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        photo.scaleType = ImageView.ScaleType.FIT_CENTER
        photo.background = background(Color.rgb(235, 241, 249), 12)
        addView(photo)
        photoNote.textSize = 12f
        photoNote.setTextColor(Color.rgb(90, 103, 120))
        photoNote.gravity = Gravity.CENTER
        photoNote.setPadding(0, dp(8), 0, dp(12))
        addView(photoNote)
        rows.orientation = VERTICAL
        addView(rows)
        protocol.setTextColor(Color.rgb(47, 76, 110))
        protocol.textSize = 13f
        protocol.setPadding(0, dp(14), 0, dp(8))
        addView(protocol)
        addView(text(context.getString(R.string.not_cryptographically_verified), 12f, Color.rgb(153, 77, 29), true).apply {
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = background(Color.rgb(255, 242, 222), 9)
        })
    }

    fun show(document: PassportDocument, bitmap: Bitmap?) {
        currentDocument = document
        currentBitmap = bitmap
        render(document, bitmap)
    }

    fun refreshLocalizedText() {
        currentDocument?.let { render(it, currentBitmap) }
    }

    private fun render(document: PassportDocument, bitmap: Bitmap?) {
        rows.removeAllViews()
        document.fields.forEachIndexed { index, (label, value) ->
            val row = LinearLayout(context).apply {
                orientation = VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = background(
                    if (index % 2 == 0) Color.rgb(241, 245, 251) else Color.WHITE, 7
                )
            }
            row.addView(text((localizedFieldLabel(label) ?: label).uppercase(), 11f, Color.rgb(89, 106, 128), true))
            row.addView(text(value.ifBlank { context.getString(R.string.not_specified) }, 16f, Color.rgb(23, 38, 63), true))
            rows.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        if (bitmap != null) {
            photo.setImageBitmap(bitmap)
            photoNote.setText(R.string.portrait_from_chip)
        } else {
            photo.setImageDrawable(null)
            photoNote.setText(R.string.portrait_decode_unavailable)
        }
        val chipAuthentication = context.getString(
            if (document.chipAuthenticationAvailable) R.string.capability_available else R.string.capability_absent
        )
        val activeAuthentication = context.getString(
            if (document.activeAuthenticationAvailable) R.string.capability_available else R.string.capability_absent
        )
        protocol.text = context.getString(R.string.nfc_access_and_faces, document.accessProtocol, document.faceCount) +
            "\n" + context.getString(R.string.chip_capabilities, chipAuthentication, activeAuthentication)
        visibility = View.VISIBLE
    }

    private fun localizedFieldLabel(label: String): String? {
        val resource = when (label) {
            "Surname" -> R.string.field_surname
            "Given names" -> R.string.field_given_names
            "Document number" -> R.string.field_document_number
            "Nationality" -> R.string.field_nationality
            "Date of birth" -> R.string.field_date_of_birth
            "Sex" -> R.string.field_sex
            "Date of expiry" -> R.string.field_date_of_expiry
            "Issuing state" -> R.string.field_issuing_state
            "Document type" -> R.string.field_document_type
            else -> null
        }
        return resource?.let(context::getString) ?: label
    }

    fun clear() {
        currentDocument = null
        currentBitmap = null
        photo.setImageDrawable(null)
        rows.removeAllViews()
        visibility = View.GONE
    }
}
