package com.valhalla.thor.ext.sample

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Keys, defaults, and the provider authority for the sample extension's config. Anything both the
 * config UI (this process) and onTrigger (Thor's process) need to agree on lives here.
 */
object Config {
    const val PREFS = "sample_prefs"

    /** Boolean, default false — a demo "feature enabled" flag toggled from the config sheet. */
    const val KEY_ENABLED = "sample_enabled"
    /** Int minutes, default 30 — a demo numeric setting driven by the config sheet's slider. */
    const val KEY_INTERVAL_MINUTES = "sample_interval_minutes"

    const val DEFAULT_ENABLED = false
    const val DEFAULT_INTERVAL_MINUTES = 30
    const val MIN_INTERVAL_MINUTES = 5
    const val MAX_INTERVAL_MINUTES = 120

    const val AUTHORITY = "com.valhalla.thor.ext.sample.config"

    // Thor's applicationId differs by build (…​.debug in debug); callers may try both.
    val THOR_PACKAGES = listOf("com.valhalla.thor", "com.valhalla.thor.debug")
}

/**
 * Config store for the sample extension. [SampleConfigActivity] (in THIS app's process) writes here
 * via `contentResolver.call`; [SampleAutomationExtension.onTrigger] (Thor's process) reads it back
 * the same way. Backed by PRIVATE prefs — the exported provider IPC is the only cross-process reach.
 *
 * Mirrors Strombringer's `StrombringerConfigProvider`: a tiny key/value `call` surface over
 * SharedPreferences, one method per type. Extend it with your own keys/methods as needed.
 */
class SampleConfigProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context!!
        val prefs = ctx.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
        val out = Bundle()
        // The key is the `arg`; defaults to KEY_ENABLED so a null-arg caller still works.
        val key = arg ?: Config.KEY_ENABLED
        when (method) {
            "set" -> prefs.edit().putBoolean(key, extras?.getBoolean("value") == true).apply()
            "get" -> out.putBoolean("value", prefs.getBoolean(key, boolDefault(key)))
            "setInt" -> prefs.edit().putInt(key, extras?.getInt("value") ?: intDefault(key)).apply()
            "getInt" -> out.putInt("value", prefs.getInt(key, intDefault(key)))
        }
        return out
    }

    private fun boolDefault(key: String): Boolean = when (key) {
        Config.KEY_ENABLED -> Config.DEFAULT_ENABLED
        else -> false
    }

    private fun intDefault(key: String): Int = when (key) {
        Config.KEY_INTERVAL_MINUTES -> Config.DEFAULT_INTERVAL_MINUTES
        else -> 0
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
