package com.omnioutdoors.trail.safety

import android.content.Context
import android.telephony.SmsManager
import com.omnioutdoors.trail.data.db.ContactEntity
import com.omnioutdoors.trail.data.db.LifelineEntity
import java.net.HttpURLConnection
import java.net.URL

/**
 * Getting the alarm out, by whatever still works.
 *
 * Ordered by what survives a bad signal. SMS gets through on one bar where
 * data will not, which is exactly the situation a hiker in trouble is in, so
 * it is tried first and a data webhook second. If nothing gets out, the alert
 * stays undelivered in the database and is retried — an alarm that failed
 * silently is worse than no alarm, because someone is relying on it.
 */
class AlertDispatcher(private val context: Context) {

    /** Returns true if the message reached at least one contact. */
    fun send(lifeline: LifelineEntity, contacts: List<ContactEntity>, body: String): Boolean {
        if (contacts.isEmpty()) return false
        val message = compose(lifeline, body)
        var delivered = false
        for (contact in contacts) {
            val ok = when (contact.method) {
                "sms" -> sendSms(contact.address, message)
                "webhook" -> postWebhook(contact.address, message)
                else -> false
            }
            delivered = delivered || ok
        }
        return delivered
    }

    private fun compose(lifeline: LifelineEntity, body: String): String = buildString {
        append(body)
        if (lifeline.lastLat != null && lifeline.lastLon != null) {
            append("\nMap: https://www.google.com/maps?q=")
            append("%.5f,%.5f".format(lifeline.lastLat, lifeline.lastLon))
        }
        append("\nLive: https://trails.omnioutdoors.app/l/${lifeline.token}")
    }

    private fun sendSms(address: String, message: String): Boolean = runCatching {
        val manager = context.getSystemService(SmsManager::class.java)
        // Long messages are split rather than truncated: the coordinates are
        // usually at the end, and they are the part that matters.
        val parts = manager.divideMessage(message)
        manager.sendMultipartTextMessage(address, null, parts, null, null)
        true
    }.getOrDefault(false)

    private fun postWebhook(url: String, message: String): Boolean = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Content-Type", "application/json")
        }
        connection.outputStream.use {
            it.write("""{"text":${quote(message)}}""".toByteArray())
        }
        val ok = connection.responseCode in 200..299
        connection.disconnect()
        ok
    }.getOrDefault(false)

    private fun quote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}
