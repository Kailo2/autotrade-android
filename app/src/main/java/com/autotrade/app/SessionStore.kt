package com.autotrade.app

import android.content.Context
import org.json.JSONObject

/** Keeps the signed-in session (dealer or customer) between app launches. */
object SessionStore {
    private const val PREFS = "autotrade_session"
    private const val KEY = "session"

    /**
     * JSON: {"token":"...","role":"dealer","dealer":{...}}
     *   or {"token":"...","role":"customer","customer":{...}}
     * or null when nobody is signed in.
     */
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

    fun role(ctx: Context): String {
        val raw = read(ctx) ?: return ""
        return try {
            val r = JSONObject(raw).optString("role", "dealer")
            if (r == "customer") "customer" else "dealer"
        } catch (e: Exception) {
            "dealer"
        }
    }

    fun save(ctx: Context, token: String, role: String, account: JSONObject) {
        val obj = JSONObject().put("token", token).put("role", role)
        if (role == "customer") obj.put("customer", account) else obj.put("dealer", account)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, obj.toString()).apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
