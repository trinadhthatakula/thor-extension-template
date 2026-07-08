package com.valhalla.thor.ext.sample

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valhalla.asgard.components.AsgardLabeledSlider
import com.valhalla.asgard.components.AsgardSettingToggleRow
import com.valhalla.thor.extension.api.ThorExtensionContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The sample extension's configuration UI, presented as a translucent [ModalBottomSheet] (the manifest
 * theme is Theme.Translucent.NoTitleBar) so it slides up over a scrim and reads as part of Thor rather
 * than a mismatched full-screen page. For a richer UI, swap the manifest theme to
 * DeviceDefault.NoActionBar and render a full-screen `Scaffold` instead (see the automation extension).
 *
 * It runs in the EXTENSION'S OWN process (Thor starts it via the CONFIGURE intent), NOT inside Thor.
 * That isolation is the whole point of the api 3.0.0 model: a config screen rendered inside Thor would
 * have to link, at runtime, against Thor's minified Compose/Asgard/kotlin-stdlib — unwinnable across an
 * independently-built plugin boundary. Here the Activity has its own full Compose/Asgard, so nothing
 * crosses the boundary; all state travels over this extension's own [SampleConfigProvider] IPC.
 */
class SampleConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Thor passes its resolved theme so this UI (own process) matches Thor's look. Absent (e.g.
        // launched directly via adb) -> null -> SampleTheme falls back to Thor's defaults. The
        // ThorExtensionContract.EXTRA_* keys are inlined String constants, so reading them here needs
        // no runtime dependency on the (compileOnly) contract.
        val themeArgs = intent?.let {
            if (it.hasExtra(ThorExtensionContract.EXTRA_THEME_MODE) || it.hasExtra(ThorExtensionContract.EXTRA_AMOLED)) {
                ThemeArgs(
                    themeMode = it.getStringExtra(ThorExtensionContract.EXTRA_THEME_MODE) ?: "SYSTEM",
                    dynamicColor = it.getBooleanExtra(ThorExtensionContract.EXTRA_DYNAMIC_COLOR, false),
                    amoled = it.getBooleanExtra(ThorExtensionContract.EXTRA_AMOLED, false),
                )
            } else null
        }
        setContent {
            SampleTheme(themeArgs) {
                SampleConfigSheet(onDismiss = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleConfigSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val uri = Uri.parse("content://" + Config.AUTHORITY)
    val scope = rememberCoroutineScope()

    // Seed each control from the provider (same-process read).
    var enabled by remember { mutableStateOf(getBool(ctx, uri, Config.KEY_ENABLED)) }
    var intervalMinutes by remember { mutableIntStateOf(getInt(ctx, uri, Config.KEY_INTERVAL_MINUTES)) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "SAMPLE EXTENSION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            AsgardSettingToggleRow(
                title = "Enable sample feature",
                subtitle = "A demo boolean persisted through this extension's own ContentProvider.",
                checked = enabled,
                onCheckedChange = { v ->
                    enabled = v
                    // Persist off the UI thread — a ContentResolver.call is a synchronous IPC.
                    scope.launch(Dispatchers.IO) { setBool(ctx, uri, Config.KEY_ENABLED, v) }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Numeric controls only make sense while the feature is on.
            if (enabled) {
                AsgardLabeledSlider(
                    label = "Run interval",
                    value = intervalMinutes.toFloat(),
                    onValueChange = { f ->
                        intervalMinutes = f.roundToInt()
                            .coerceIn(Config.MIN_INTERVAL_MINUTES, Config.MAX_INTERVAL_MINUTES)
                    },
                    // Persist only when the drag ends — avoids an IPC per frame — and off the UI thread.
                    onValueChangeFinished = {
                        scope.launch(Dispatchers.IO) {
                            setInt(ctx, uri, Config.KEY_INTERVAL_MINUTES, intervalMinutes)
                        }
                    },
                    valueRange = Config.MIN_INTERVAL_MINUTES.toFloat()..
                            Config.MAX_INTERVAL_MINUTES.toFloat(),
                    valueLabel = "$intervalMinutes min",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun getBool(ctx: Context, uri: Uri, key: String): Boolean = runCatching {
    ctx.contentResolver.call(uri, "get", key, null)?.getBoolean("value") == true
}.getOrDefault(false)

private fun setBool(ctx: Context, uri: Uri, key: String, value: Boolean) {
    runCatching {
        ctx.contentResolver.call(uri, "set", key, Bundle().apply { putBoolean("value", value) })
    }
}

private fun getInt(ctx: Context, uri: Uri, key: String): Int = runCatching {
    ctx.contentResolver.call(uri, "getInt", key, null)?.getInt("value")
        ?: Config.DEFAULT_INTERVAL_MINUTES
}.getOrDefault(Config.DEFAULT_INTERVAL_MINUTES)

private fun setInt(ctx: Context, uri: Uri, key: String, value: Int) {
    runCatching {
        ctx.contentResolver.call(uri, "setInt", key, Bundle().apply { putInt("value", value) })
    }
}
