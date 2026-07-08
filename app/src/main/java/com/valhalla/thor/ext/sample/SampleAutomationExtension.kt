@file:Suppress("unused")

package com.valhalla.thor.ext.sample

import android.content.Context
import android.net.Uri
import com.valhalla.thor.extension.api.AutomationExtension
import com.valhalla.thor.extension.api.ExtensionDataStore
import com.valhalla.thor.extension.api.Logger
import com.valhalla.thor.extension.api.ShellExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The canonical Thor extension in the api 3.0.0 model. Thor loads THIS class into ITS OWN process (via
 * a `PathClassLoader` parented to Thor's classloader) to read the metadata shown in the Extension
 * Manager and to run [onTrigger] when a registered event fires. It must therefore stay free of
 * Compose/Asgard — anything that would link against Thor's minified runtime is forbidden here (that
 * coupling is exactly what broke the old `@Composable ConfigurationScreen`, removed from the api in
 * 3.0.0 along with `onBackPressed()` and the `AppIcon()` helper).
 *
 * The configuration UI now lives in [SampleConfigActivity], which Thor launches by Intent
 * (`ThorExtensionContract.ACTION_CONFIGURE`) so it runs in THIS app's OWN process with its own full
 * Compose/Asgard. That UI persists settings through [SampleConfigProvider] (own-process private
 * prefs), which [onTrigger] reads back via the same provider IPC.
 */
class SampleAutomationExtension : AutomationExtension {

    override val name: String = "Sample Extension"
    override val description: String = "A starter extension: an out-of-process config Activity plus a background onTrigger hook."
    override val version: String = "1.0.0"
    override val author: String = "Your Name"

    /**
     * Optional background hook, called by Thor when a registered event fires. Runs off the UI, in
     * Thor's process. Use [shellExecutor] for privileged commands (root/Shizuku/Dhizuku) and
     * [dataStore] for host-side persistence. This demo just reads its own config and logs what it
     * would do — replace the body with your real automation.
     */
    override suspend fun onTrigger(
        context: Context,
        eventType: String,
        shellExecutor: ShellExecutor,
        dataStore: ExtensionDataStore,
    ) {
        // Read settings the out-of-process config UI wrote, via the extension's own provider IPC.
        val enabled = readBool(context, Config.KEY_ENABLED)
        val intervalMinutes = readInt(context, Config.KEY_INTERVAL_MINUTES, Config.DEFAULT_INTERVAL_MINUTES)

        Logger.d(
            "SampleExtension",
            "onTrigger event=$eventType enabled=$enabled interval=${intervalMinutes}m",
        )

        if (!enabled) return

        // A tiny, safe demo action: read a device property through the host's privilege gateway.
        val (_, output) = shellExecutor.execute("getprop ro.product.model")
        Logger.d("SampleExtension", "device model = ${output?.trim().orEmpty()}")
    }

    /**
     * Reads a boolean from [SampleConfigProvider] (the config UI writes to the extension's own prefs).
     * A `ContentResolver.call` is a synchronous IPC, so run it on [Dispatchers.IO] rather than block
     * the (possibly main) thread onTrigger was invoked on.
     */
    private suspend fun readBool(context: Context, key: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse("content://" + Config.AUTHORITY)
            context.contentResolver.call(uri, "get", key, null)?.getBoolean("value") == true
        }.getOrDefault(false)
    }

    /** Reads an int from [SampleConfigProvider], falling back to [default] on any failure. */
    private suspend fun readInt(context: Context, key: String, default: Int): Int = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse("content://" + Config.AUTHORITY)
            context.contentResolver.call(uri, "getInt", key, null)?.getInt("value") ?: default
        }.getOrDefault(default)
    }
}
