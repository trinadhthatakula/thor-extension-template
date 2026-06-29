# Thor App Manager — Extension Template

This repository is a template for building custom extensions/plugins for the
[Thor App Manager](https://github.com/trinadhthatakula/Thor). Extensions let modular features —
configuration screens, automation rules, custom manufacturer debloat lists, and more — be loaded
dynamically by the core application.

---

## What changed (read this first)

Earlier versions of this template **vendored a copy** of the extension contract interfaces into a
local `com.valhalla.thor.extension.api` package. That is gone. The contract is now a published
library on **Maven Central**:

```
io.github.trinadhthatakula:thor-extension-api:1.0.0
```

You depend on it as **`compileOnly`** — never bundle it. There is also a shared, theme-agnostic
Compose component library, **Asgard** (`com.trinadhthatakula:asgard:1.0.0`), that Thor itself uses;
your extension UI should use it too so it matches the host.

---

## Two ways an extension can present UI

| | **Composable screen** (recommended) | Launcher Activity (alternative) |
|---|---|---|
| What you provide | A `@Composable ConfigurationScreen(...)` on your extension class | A normal `Activity` in your APK |
| Where it runs | **Inside Thor's process**, in Thor's Compose runtime and `MaterialTheme` | **Your extension's own process** |
| How it's shown | Thor renders it in **Settings → Manage Extensions** | Started as a separate screen |
| Asgard / Compose scope | **`compileOnly`** — Thor provides them at runtime | `implementation` — you must bundle them |
| Look & feel | Inherits Thor's theme automatically | You supply your own theme |

**We recommend the Composable approach.** It's how Thor's own
[`thor-automation-extension`](https://github.com/trinadhthatakula/Thor-Extensions) works: it feels
native, needs no extra process, and your APK stays tiny because the host provides the UI toolkit.
This template ships a working example of it.

> The launcher-Activity option remains valid if you need a fully standalone screen — but then
> Compose and Asgard must be `implementation` (bundled), because your Activity runs in your own
> process. This template is configured for the recommended Composable approach.

---

## How a Composable extension runs (this decides your dependency scopes)

1. Thor scans installed apps for the package prefix `com.valhalla.thor.ext.` and reads your
   `thor.extension.class` meta-data.
2. It loads that class with a `PathClassLoader` whose **parent is Thor's own classloader**, and
   casts it to a contract interface (`AutomationExtension`, `DebloatExtension`, …).
3. When the user opens your extension, Thor calls your `ConfigurationScreen(...)` Composable
   **directly, inside its own UI** — already wrapped in Thor's `MaterialTheme`.

Because your code executes in **Thor's** process with **Thor's** classloader as the parent, the
contract classes, Asgard, and Compose all resolve from the **host at runtime**. So you compile
against them but must **not** ship them:

```kotlin
compileOnly(libs.thor.extension.api)   // io.github.trinadhthatakula:thor-extension-api:1.0.0
compileOnly(libs.asgard)               // com.trinadhthatakula:asgard:1.0.0
compileOnly(platform(libs.androidx.compose.bom))
compileOnly(libs.androidx.ui)
compileOnly(libs.androidx.material3)
```

Bundling the contract would also break the cross-classloader `instanceof` check Thor uses to
recognize your extension. (A verified build of this template ships **zero** of these classes in the
APK — see [Verifying](#verifying-your-build).)

---

## Project Structure

```
thor-extension-template/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle/
│   └── libs.versions.toml          # thor-extension-api + asgard + compose pinned here
└── app/
    ├── build.gradle.kts            # everything host-provided is compileOnly
    └── src/main/
        ├── AndroidManifest.xml     # points thor.extension.class at the active extension
        └── java/com/valhalla/thor/ext/sample/
            ├── SampleAutomationExtension.kt  # ← active: Composable screen built with Asgard
            └── SampleDebloatExtension.kt     # alternative example: a data-only contract
```

---

## Customize & Build

### 1. Rename the package
Thor discovers extensions by application IDs starting with `com.valhalla.thor.ext.`.
- Change `applicationId` and `namespace` in `app/build.gradle.kts` (e.g. `com.valhalla.thor.ext.samsung`).
- Move your sources to match.

### 2. Implement a contract

**Recommended — a Composable screen** (`SampleAutomationExtension.kt`):

```kotlin
class MyExtension : AutomationExtension {
    override val name = "My Extension"
    override val description = "…"
    override val version = "1.0.0"
    override val author = "Your Name"

    // Optional background hook; no-op if you only need a settings screen.
    override fun onTrigger(context: Context, eventType: String,
                           shellExecutor: ShellExecutor, dataStore: ExtensionDataStore) {}

    @Composable
    override fun ConfigurationScreen(shellExecutor: ShellExecutor,
                                     dataStore: ExtensionDataStore, onBack: () -> Unit) {
        AsgardHeader(title = name, onNavigateBack = onBack)
        // … build the rest with Asgard + Material 3; it inherits Thor's theme.
    }
}
```

Thor hands you two host services in both methods:
- `ShellExecutor.execute(cmd)` — run a command through Thor's active privilege gateway (root/Shizuku/Dhizuku) and get back `(exitCode, output)`.
- `ExtensionDataStore` — `saveString` / `getString` / `deleteString` / `getAllKeys` for persistence (call off the main thread).

**Alternative — a data-only extension** (`SampleDebloatExtension.kt`): implement `DebloatExtension`
and return `ExtensionDebloatItem`s; no UI at all. Point the manifest at this class instead if that's
all you need.

### 3. Declare the entry point
In `app/src/main/AndroidManifest.xml`, point `thor.extension.class` at your implementation:

```xml
<application android:hasCode="true">
    <meta-data
        android:name="thor.extension.class"
        android:value="com.valhalla.thor.ext.sample.SampleAutomationExtension" />
    <meta-data
        android:name="thor.extension.api.version"
        android:value="1" />
</application>
```

### 4. Build & install
```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```
Open **Thor → Settings → Manage Extensions**, then tap your extension to open its screen.

---

## Verifying your build

Because every host-provided dependency is `compileOnly`, none of those classes should appear in your
APK. To confirm:

```bash
# Should print nothing — the contract is NOT bundled:
$ANDROID_HOME/build-tools/*/dexdump app/build/outputs/apk/debug/*.dex \
  | grep "Class descriptor" | grep "com/valhalla/thor/extension/api"
```

---

## Security & Signature Verification

- **Debug builds of Thor** bypass signature checking so you can install and test extensions freely.
- **Release builds of Thor** require every loaded extension to be signed with the **exact same
  signing certificate** as Thor Core. To run a custom extension against a release build, sign it
  with the identical certificate.
