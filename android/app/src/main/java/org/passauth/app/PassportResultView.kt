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

        addView(text("PASSPORT DATA", 12f, Color.rgb(67, 87, 115), true))
        addView(text("Read from NFC chip", 21f, Color.rgb(23, 38, 63), true).apply {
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
        addView(text("NOT CRYPTOGRAPHICALLY VERIFIED", 12f, Color.rgb(153, 77, 29), true).apply {
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = background(Color.rgb(255, 242, 222), 9)
        })
    }

    fun show(document: PassportDocument, bitmap: Bitmap?) {
        rows.removeAllViews()
        document.fields.forEachIndexed { index, (label, value) ->
            val row = LinearLayout(context).apply {
                orientation = VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = background(
                    if (index % 2 == 0) Color.rgb(241, 245, 251) else Color.WHITE, 7
                )
            }
            row.addView(text(label.uppercase(), 11f, Color.rgb(89, 106, 128), true))
            row.addView(text(value.ifBlank { "Not specified" }, 16f, Color.rgb(23, 38, 63), true))
            rows.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        if (bitmap != null) {
            photo.setImageBitmap(bitmap)
            photoNote.text = "Portrait from passport chip"
        } else {
            photo.setImageDrawable(null)
            photoNote.text = "Portrait decoding unavailable for this image format"
        }
        protocol.text = "NFC access: " + document.accessProtocol + " | Face images: " + document.faceCount +
            "\nChip capabilities: Chip Authentication=" + (if (document.chipAuthenticationAvailable) "available" else "absent") +
                ", Active Authentication=" + (if (document.activeAuthenticationAvailable) "available" else "absent")
        visibility = View.VISIBLE
    }

    fun clear() {
        photo.setImageDrawable(null)
        rows.removeAllViews()
        visibility = View.GONE
    }
}
