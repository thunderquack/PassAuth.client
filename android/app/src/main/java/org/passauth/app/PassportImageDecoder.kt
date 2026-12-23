package org.passauth.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.gemalto.jp2.JP2Decoder

internal object PassportImageDecoder {
    fun decode(document: PassportDocument): Bitmap? {
        val bytes = document.photo ?: return null
        if (bytes.isEmpty()) return null
        val mime = document.photoMime.orEmpty().lowercase()
        val jp2Signature = bytes.size >= 12 &&
            bytes.sliceArray(4..7).contentEquals(byteArrayOf(0x6a, 0x50, 0x20, 0x20))
        val j2kSignature = bytes.size >= 4 &&
            bytes[0] == 0xff.toByte() && bytes[1] == 0x4f.toByte() &&
            bytes[2] == 0xff.toByte() && bytes[3] == 0x51.toByte()
        val jpeg2000 = mime.contains("jp2") || mime.contains("jpeg2000") ||
            mime.contains("j2k") || jp2Signature || j2kSignature

        return if (jpeg2000) {
            JP2Decoder(bytes).decode()
        } else {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: JP2Decoder(bytes).decode()
        }
    }
}
