package com.retro.launcher.core

import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/** Only a validated payment URI can leave the scanner after two identical reads. */
internal class QrTrigger(private val paymentsOnly: Boolean) {
    private val reader = QRCodeReader()
    var paymentUri: String? = null
        private set
    private var last: String? = null
    private var seen = 0L

    fun scan(luma: ByteArray, width: Int, height: Int, now: Long): Boolean {
        val source = PlanarYUVLuminanceSource(luma,width,height,0,0,width,height,false)
        val code = try {
            reader.decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: ReaderException) { null }
        return accept(code,now)
    }

    fun accept(code: String?, now: Long): Boolean {
        paymentUri = null
        val payment = code?.let { validatedUpi(it) }
        if (code.isNullOrBlank() || (payment == null && (paymentsOnly || code.startsWith("upi:", true)))) {
            last = null
            return false
        }
        if (code == last && now - seen in 180L..1100L) {
            last = null
            paymentUri = payment
            return true
        }
        last = code
        seen = now
        return false
    }

    // Keep the original encoded query (including merchant references and signatures).
    private fun validatedUpi(text: String): String? {
        if (text.length > 4096) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (!uri.scheme.equals("upi", true) || !uri.rawAuthority.equals("pay", true) ||
            uri.rawPath.orEmpty() !in listOf("", "/") || uri.rawFragment != null) return null
        val query = uri.rawQuery ?: return null
        val fields = mutableMapOf<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val key = pair.substringBefore('=').lowercase(Locale.ROOT)
            if (!key.matches(Regex("[a-z0-9_.-]+")) || key in fields || '=' !in pair) return null
            val value = URLDecoder.decode(pair.substringAfter('='), "UTF-8")
            if (value.any { it.isISOControl() }) return null
            fields[key] = value
        }
        if (!fields["pa"].orEmpty().matches(Regex("[A-Za-z0-9._+-]+@[A-Za-z0-9.-]+"))) return null
        val amount = fields["am"].orEmpty()
        if (amount.isNotEmpty() && !amount.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?"))) return null
        if (!fields.getOrDefault("cu","INR").equals("INR", true)) return null
        return "upi://pay?$query"
    }
}
