@file:Suppress("unused")

package com.valhalla.thor.ext.sample

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.valhalla.asgard.components.AsgardHeader
import com.valhalla.asgard.components.ConnectedButtonGroup
import com.valhalla.asgard.components.ConnectedButtonGroupItem
import com.valhalla.asgard.components.StatusChip
import com.valhalla.thor.extension.api.AutomationExtension
import com.valhalla.thor.extension.api.ExtensionDataStore
import com.valhalla.thor.extension.api.Logger
import com.valhalla.thor.extension.api.ShellExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The **recommended** kind of Thor extension: it provides a [ConfigurationScreen] Composable that
 * Thor renders directly inside its own "Manage Extensions" screen.
 *
 * Because Thor loads this class into ITS OWN process (via a `PathClassLoader` parented to Thor's
 * classloader) and invokes [ConfigurationScreen] within ITS OWN Compose runtime and
 * [MaterialTheme], you do not host the UI yourself — and the contract, Asgard, and Compose are all
 * provided by Thor at runtime (declared `compileOnly`, see app/build.gradle.kts). Asgard's
 * theme-agnostic components automatically adopt Thor's theme.
 *
 * The only Composable contract today is [AutomationExtension]; implement [onTrigger] for optional
 * background automation (it can be a no-op if your extension is configuration-only).
 */
class SampleAutomationExtension : AutomationExtension {

    override val name: String = "Sample Extension"
    override val description: String = "A starter extension with a Composable screen built using Asgard."
    override val version: String = "1.0.0"
    override val author: String = "Your Name"

    /**
     * Optional background hook, called by Thor when a registered event fires. Runs off the UI in
     * Thor's process. Use [shellExecutor] for privileged commands and [dataStore] for persistence.
     */
    override suspend fun onTrigger(
        context: Context,
        eventType: String,
        shellExecutor: ShellExecutor,
        dataStore: ExtensionDataStore,
    ) {
        Logger.d("SampleExtension", "onTrigger received event: $eventType")
    }

    @Composable
    override fun ConfigurationScreen(
        shellExecutor: ShellExecutor,
        dataStore: ExtensionDataStore,
        onBack: () -> Unit,
    ) {
        val scope = rememberCoroutineScope()

        // --- Persisted state via the host-provided ExtensionDataStore (off the main thread) ---
        var tapCount by remember { mutableIntStateOf(0) }
        remember {
            scope.launch(Dispatchers.IO) {
                tapCount = dataStore.getString(KEY_TAP_COUNT)?.toIntOrNull() ?: 0
            }
            Unit
        }

        // --- A shell command run through the host-provided ShellExecutor ---
        var deviceModel by remember { mutableStateOf("(tap to read)") }

        var selectedTab by remember { mutableIntStateOf(0) }
        val tabs = listOf("Overview", "About")

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                // Asgard's signature header, with a back button wired to Thor's navigation.
                AsgardHeader(title = name, onNavigateBack = onBack)

                Row(modifier = Modifier.padding(horizontal = 24.dp)) {
                    ConnectedButtonGroup(
                        items = tabs.map { ConnectedButtonGroupItem.Label(it) },
                        selectedIndex = selectedTab,
                        onItemSelected = { selectedTab = it },
                    )
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusChip(text = "v$version")
                    StatusChip(
                        text = "Taps: $tapCount",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                    StatusChip(
                        text = deviceModel,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    )
                }

                Text(
                    text = "This screen is rendered by Thor using your extension's Composable. " +
                        "Asgard components read Thor's MaterialTheme, so they match the host's look.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp),
                )

                Row(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Demonstrates persistence: increment a counter and save it via the data store.
                    Button(onClick = {
                        tapCount += 1
                        scope.launch(Dispatchers.IO) {
                            dataStore.saveString(KEY_TAP_COUNT, tapCount.toString())
                        }
                    }) { Text("Increment") }

                    // Demonstrates privileged shell access via the host executor.
                    Button(onClick = {
                        scope.launch {
                            val (_, output) = withContext(Dispatchers.IO) {
                                shellExecutor.execute("getprop ro.product.model")
                            }
                            deviceModel = output?.trim().takeUnless { it.isNullOrEmpty() } ?: "unknown"
                        }
                    }) { Text("Read device model") }
                }

                Spacer(Modifier.height(32.dp))
            }
        }
    }

    private companion object {
        const val KEY_TAP_COUNT = "tap_count"
    }
}
