package com.autotrade.app

import android.content.Context
import org.json.JSONObject

/** Keeps the dealer session (token + dealer) between app launches. */
object SessionStore {
    private const val PREFS = "autotrade_session"
    private const val KEY = "session"

    /** JSON: {"token":"...","dealer":{...}} or null when nobody is signed in. */
    fun read(ctx: Context): String? {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return if (raw.isNullOrBlank()) null else raw
    }

    fun token(ctx: Context): String {
        val raw = read(ctx) ?: return ""
        return try {
            JSONObject(raw).optString("token", "")
        } catch (e: Exception) {
            ""
        }
    }

    fun save(ctx: Context, token: String, dealer: JSONObject) {
        val obj = JSONObject().put("token", token).put("dealer", dealer)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, obj.toString()).apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
