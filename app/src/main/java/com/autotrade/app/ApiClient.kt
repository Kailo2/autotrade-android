package com.autotrade.app

import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.Key
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Minimal HTTPS client for the AutoTrade API.
 * The host (InfinityFree) serves a small JavaScript AES challenge to new
 * clients. We solve it natively (AES-128-CBC, no padding), keep the __test
 * cookie and retry the request. Nothing is proxied; data goes straight to
 * https://autotrade.site.je.
 */
object ApiClient {
    const val BASE = "https://autotrade.site.je"

    private const val UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 AutoTradeApp/1.0"

    private val challengeRegex = Regex(
        "var\\s+a=toNumbers\\(\"([0-9a-fA-F]+)\"\\),b=toNumbers\\(\"([0-9a-fA-F]+)\"\\),c=toNumbers\\(\"([0-9a-fA-F]+)\"\\)"
    )

    @Volatile
    private var cookie: String? = null

    data class Result(val status: Int, val body: String)

    fun request(method: String, url: String, headers: Map<String, String>, body: String?): Result {
        var res = execute(method, url, headers, body)
        var attempt = 0
        while (attempt < 2 && isChallenge(res.body)) {
            val solved = solveChallenge(res.body) ?: break
            cookie = solved
            res = execute(method, url, headers, body)
            attempt++
        }
        return res
    }

    private fun isChallenge(text: String): Boolean {
        return text.length < 4000 && text.contains("slowAES.decrypt") && text.contains("aes.js")
    }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun solveChallenge(html: String): String? {
        return try {
            val m = challengeRegex.find(html) ?: return null
            val key: Key = SecretKeySpec(hexToBytes(m.groupValues[1]), "AES")
            val iv = IvParameterSpec(hexToBytes(m.groupValues[2]))
            val data = hexToBytes(m.groupValues[3])
            val cipher = Cipher.getInstance("AES/CBC/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, iv)
            val out = cipher.doFinal(data)
            out.joinToString("") { String.format("%02x", it.toInt() and 0xff) }
        } catch (e: Exception) {
            null
        }
    }

    private fun execute(method: String, urlStr: String, headers: Map<String, String>, body: String?): Result {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method.uppercase()
                connectTimeout = 20000
                readTimeout = 25000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.8")
                cookie?.let { setRequestProperty("Cookie", "__test=$it") }
                for ((k, v) in headers) {
                    val kl = k.lowercase()
                    if (kl == "content-type" || kl == "authorization" || kl == "accept" || kl == "x-admin-key") {
                        setRequestProperty(k, v)
                    }
                }
                if (body != null && body.isNotEmpty() && method.uppercase() != "GET" && method.uppercase() != "HEAD") {
                    doOutput = true
                    if (getRequestProperty("Content-Type") == null) {
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val status = conn.responseCode
            val stream = if (status in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { r: BufferedReader -> r.readText() } ?: ""
            return Result(status, text)
        } catch (e: Exception) {
            return Result(0, "")
        } finally {
            conn?.disconnect()
        }
    }

    fun encodeBase64(text: String): String {
        return Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    /** JSON POST to /api/... (used by the native login screen). */
    fun postJson(path: String, body: JSONObject): Result {
        val headers = mapOf(
            "Content-Type" to "application/json; charset=utf-8",
            "Accept" to "application/json"
        )
        return request("POST", BASE + path, headers, body.toString())
    }

    /** JSON GET to /api/... with an optional bearer token. */
    fun getJson(path: String, token: String?): Result {
        val headers = HashMap<String, String>()
        headers["Accept"] = "application/json"
        if (!token.isNullOrEmpty()) {
            headers["Authorization"] = "Bearer $token"
        }
        return request("GET", BASE + path, headers, null)
    }
}
