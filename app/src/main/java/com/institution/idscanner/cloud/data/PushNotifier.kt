package com.institution.idscanner.cloud.data

import android.util.Log
import com.institution.idscanner.cloud.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Tells the PHP push endpoint (fcm-push/notify.php on the madrasa's
 * hosting) that a scan just landed, so it can send an instant FCM
 * push to the student's guardians via FCM HTTP v1. No Blaze / Cloud
 * Functions involved.
 *
 * Fire-and-forget BY DESIGN: the Firestore write has already
 * succeeded before this is called, and a slow or failing endpoint
 * must never block scanning, the UI, or the next scan. Every failure
 * is swallowed here (a warning log line only) — the guardian still
 * sees the scan in the app's live Firestore reads, and the next scan
 * retries the push.
 *
 * Configuration comes from BuildConfig fields populated from
 * local.properties (`fcm.push.url`, `fcm.push.secret`) — see
 * app/build.gradle.kts and local.properties.example. When both are
 * empty (no local.properties / no CI secrets) the notifier is a
 * no-op and scanning works exactly as before.
 *
 * NOTE on the secret: it is compiled into the APK's BuildConfig, so
 * anyone who unpacks the APK can read it. That is acceptable here
 * ONLY because the endpoint itself verifies, for every POST, that
 * today's attendance/dismissal document really exists in Firestore
 * and sends at most one notification per student + event per day —
 * a leaked secret alone cannot invent notifications. The secret is
 * still never committed to git: local builds read local.properties
 * (gitignored) and CI reads GitHub secrets.
 */
object PushNotifier {

    const val EVENT_ATTENDANCE = "attendance"
    const val EVENT_DISMISSAL = "dismissal"

    private const val TAG = "PushNotifier"
    private const val CONNECT_TIMEOUT_MS = 4000
    private const val READ_TIMEOUT_MS = 4000
    private val ID_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9\\- ]{0,31}$")

    /**
     * Enqueues one webhook POST on Dispatchers.IO. Returns immediately.
     * Safe to call even when push is not configured (no-op).
     */
    fun notifyAsync(scope: CoroutineScope, studentId: String, event: String) {
        val url = BuildConfig.FCM_PUSH_URL
        val secret = BuildConfig.FCM_PUSH_SECRET
        if (url.isBlank() || secret.isBlank()) return
        if (event != EVENT_ATTENDANCE && event != EVENT_DISMISSAL) return
        if (!ID_PATTERN.matches(studentId)) return
        scope.launch(Dispatchers.IO) {
            runCatching { post(url, secret, studentId, event) }
                .onFailure { e -> Log.w(TAG, "Push webhook failed: ${e.message}") }
        }
    }

    private fun post(url: String, secret: String, studentId: String, event: String) {
        val body = "{\"studentId\":\"${jsonEscape(studentId)}\"," +
            "\"event\":\"${jsonEscape(event)}\"," +
            "\"timestamp\":${System.currentTimeMillis() / 1000}}"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $secret")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            // The response body is small JSON; read it only to let the
            // request complete cleanly. Only the status is logged —
            // never the secret, and the endpoint never returns tokens.
            val code = connection.responseCode
            try {
                (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }
            } catch (e: Exception) {
                // Ignored: a failed body read must not fail the scan.
                Log.d(TAG, "Push response body unread: ${e.message}")
            }
            Log.d(TAG, "Push webhook posted, http=$code")
        } finally {
            connection?.disconnect()
        }
    }

    private fun jsonEscape(value: String): String {
        val out = StringBuilder()
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }
}
