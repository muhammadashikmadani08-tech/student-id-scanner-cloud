package com.institution.idscanner.cloud.data

import android.util.Log
import com.institution.idscanner.cloud.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Talks to the guardian-email verification endpoint
 * (fcm-push/verify.php on the madrasa's hosting — plain PHP, no
 * Blaze / Cloud Functions). The endpoint sends a 6-digit code to
 * the guardian's Gmail and checks a code the admin types in.
 *
 * Pattern follows PushNotifier.kt: HttpURLConnection only,
 * Dispatchers.IO, short timeouts. Unlike the fire-and-forget push,
 * these calls are awaited by the verification dialog, because the
 * dialog must show the result — but a failure is always returned
 * as a visible error message, never thrown, and never blocks the
 * student save (the save already completed before the dialog
 * appears; a pending link can be verified later from the
 * student profile screen).
 *
 * Authentication reuses the SAME shared secret as the FCM push
 * endpoint (BuildConfig.FCM_PUSH_SECRET, from local.properties /
 * GitHub secrets — never committed). The verify endpoint URL
 * comes from BuildConfig.VERIFY_URL (`verify.url` in
 * local.properties). When either is empty the calls fail with a
 * setup message instead of guessing a URL.
 *
 * The server never returns the code, and this client never logs
 * it. Only the generic {ok} result is read here.
 */
object GuardianVerifyClient {

    sealed class Result {
        object Success : Result()
        data class Failure(val message: String) : Result()
    }

    private const val TAG = "GuardianVerify"
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 5000

    /** Asks the server to send a fresh code to [email]. */
    suspend fun sendCode(email: String, studentId: String): Result =
        post("send", email, studentId, null)

    /** Asks the server to check [code] for [email]. */
    suspend fun verifyCode(email: String, studentId: String, code: String): Result =
        post("verify", email, studentId, code)

    private suspend fun post(
        action: String,
        email: String,
        studentId: String,
        code: String?
    ): Result = withContext(Dispatchers.IO) {
        val url = BuildConfig.VERIFY_URL
        val secret = BuildConfig.FCM_PUSH_SECRET
        if (url.isBlank() || secret.isBlank()) {
            return@withContext Result.Failure(
                "যাচাই সার্ভার ঠিক করা হয়নি। পরে আবার চেষ্টা করুন।"
            )
        }
        val body = buildString {
            append("{\"action\":\"").append(jsonEscape(action)).append("\"")
            append(",\"email\":\"").append(jsonEscape(email.trim().lowercase())).append("\"")
            append(",\"studentId\":\"").append(jsonEscape(studentId)).append("\"")
            if (code != null) {
                append(",\"code\":\"").append(jsonEscape(code)).append("\"")
            }
            append("}")
        }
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
            val responseCode = connection.responseCode
            val responseBody = try {
                (if (responseCode in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
            } catch (e: Exception) {
                ""
            }
            if (responseCode in 200..299 && responseBody.contains("\"ok\":true")) {
                Result.Success
            } else {
                Log.w(TAG, "Verify endpoint failed, http=$responseCode")
                Result.Failure(
                    if (action == "send") "কোড পাঠানো যায়নি। আবার চেষ্টা করুন।"
                    else "কোডটি মেলেনি। আবার দেখে বসান।"
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Verify request failed: ${e.message}")
            Result.Failure("ইন্টারনেট সমস্যা হয়েছে। আবার চেষ্টা করুন।")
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
