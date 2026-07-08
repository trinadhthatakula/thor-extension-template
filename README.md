# Thor App Manager — Extension Template

This repository is a template for building custom extensions/plugins for the
[Thor App Manager](https://github.com/trinadhthatakula/Thor). Extensions let modular features —
configuration screens, automation rules, custom manufacturer debloat lists, and more — be loaded
dynamically by the core application.

---

## What changed in api 3.0.0 (read this first)

The extension contract is a published library on **Maven Central**:

```
com.trinadhthatakula:thor-extension-api:3.0.0
```

**3.0.0 removed the in-host UI model.** The old `@Composable AutomationExtension.ConfigurationScreen(...)`,
`AutomationExtension.onBackPressed()`, and the `@Composable AppIcon()` helper are **gone**. Thor no
longer renders any Composable that lives inside your extension.

Instead, your extension ships its **own exported Activity** for configuration. Thor launches it with
an intent (`ThorExtensionContract.ACTION_CONFIGURE`), so the UI runs **in your extension's own
process** with **its own bundled Compose/Asgard**. `AutomationExtension` is now purely:

```kotlin
suspend fun onTrigger(
    context: Context,
    eventType: String,
    shellExecutor: ShellExecutor,
    dataStore: ExtensionDataStore,
)
```

### Why the model changed

A config screen rendered *inside* Thor had to link, at runtime, against Thor's **minified**
Compose/Asgard/kotlin-stdlib (R8-stripped, parent-first classloading). That is unwinnable across an
independently-built plugin boundary — the reason the old in-host screen was fragile. With the config
UI in your own Activity/process, **nothing `@Composable` crosses into Thor**, so your extension is
self-contained and immune to Thor's R8.

---

## Dependency scopes (this is the crux)

| Dependency | Scope | Why |
|---|---|---|
| `thor-extension-api` | **`compileOnly`** | Only the classes Thor loads *into its own process* (`SampleAutomationExtension`, `SampleDebloatExtension`) touch it, and parent-first classloading resolves it to Thor's copy. Bundling it would also break the cross-classloader `instanceof` check Thor uses to recognise your extension. |
| `asgard`, Compose, Material 3 | **`implementation`** (bundled) | Your config **Activity** runs in *your own* process, so it must carry its own UI toolkit. |

`ThorExtensionContract.ACTION_CONFIGURE` / `EXTRA_*` are inlined `const` strings, so reading them in
your Activity carries **no** runtime dependency on the (compileOnly) contract.

---

## How the pieces fit together

```
Thor's process                         │  Your extension's process
───────────────────────────────────────┼──────────────────────────────────────────
SampleAutomationExtension               │  SampleConfigActivity   (Compose UI)
  • metadata (name/version/…)           │    • reads EXTRA_* theme hints from Thor
  • onTrigger(context, event, …)  ──────┼──▶ • persists settings via ↓
        │                               │  SampleConfigProvider   (exported ContentProvider)
        └── reads settings back ────────┼──▶     • PRIVATE SharedPreferences
            via provider IPC            │
```

1. Thor scans installed apps for the package prefix `com.valhalla.thor.ext.` and reads your
   `thor.extension.class` meta-data.
2. It loads that class with a `PathClassLoader` parented to Thor's classloader and casts it to a
   contract interface (`AutomationExtension`, `DebloatExtension`, …) to show it and run `onTrigger`.
3. When the user taps **Configure**, Thor starts your exported Activity via
   `ACTION_CONFIGURE`, passing its resolved theme (`EXTRA_THEME_MODE` / `EXTRA_DYNAMIC_COLOR` /
   `EXTRA_AMOLED`). Your Activity renders in **its own** process/theme and persists settings to your
   **own** `ContentProvider`. `onTrigger` (in Thor's process) reads those settings back over the same
   provider IPC.

---

## Project Structure

```
thor-extension-template/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties               # android.enableR8.fullMode=false (protects Compose default args)
├── gradle/
│   └── libs.versions.toml          # thor-extension-api 3.0.0 (compileOnly) + asgard 2.0.0 (bundled)
└── app/
    ├── build.gradle.kts            # api compileOnly; Compose/Asgard implementation; minify on
    ├── proguard-rules.pro          # keeps the name-referenced entry points
    └── src/main/
        ├── AndroidManifest.xml     # thor.extension.class + api.version 2 + exported Activity/provider
        └── java/com/valhalla/thor/ext/sample/
            ├── SampleAutomationExtension.kt  # metadata + onTrigger (loaded into Thor's process)
            ├── SampleConfigActivity.kt       # exported config UI (translucent ModalBottomSheet)
            ├── SampleConfigProvider.kt       # exported ContentProvider + Config keys/defaults
            ├── ExtTheme.kt                   # copy of Thor's Asgardian theme (applies EXTRA_* hints)
            └── SampleDebloatExtension.kt     # alternative example: a data-only contract, no UI
```

---

## Customize & Build

### 1. Rename the package
Thor discovers extensions by application IDs starting with `com.valhalla.thor.ext.`.
- Change `applicationId` and `namespace` in `app/build.gradle.kts` (e.g. `com.valhalla.thor.ext.samsung`).
- Move your sources to match and update the `authorities` + `Config.AUTHORITY` to your package.

### 2. Implement the contract
`SampleAutomationExtension` stays free of Compose — metadata plus an optional `suspend onTrigger`:

```kotlin
class MyExtension : AutomationExtension {
    override val name = "My Extension"
    override val description = "…"
    override val version = "1.0.0"
    override val author = "Your Name"

    override suspend fun onTrigger(
        context: Context, eventType: String,
        shellExecutor: ShellExecutor, dataStore: ExtensionDataStore,
    ) {
        // Read your ContentProvider settings; run privileged shell commands; persist via dataStore.
    }
}
```

Thor hands you two host services in `onTrigger`:
- `ShellExecutor.execute(cmd)` — run a command through Thor's active privilege gateway
  (root/Shizuku/Dhizuku) and get back `(exitCode, output)` (`suspend`).
- `ExtensionDataStore` — `saveString` / `getString` / `deleteString` / `getAllKeys` for host-side
  persistence (all `suspend`).

### 3. Build the config UI in your own Activity
`SampleConfigActivity` is a translucent `ModalBottomSheet` (manifest theme
`Theme.Translucent.NoTitleBar`). It:
- reads Thor's theme from the `EXTRA_*` intent extras and applies `SampleTheme` from `ExtTheme.kt`
  (a verbatim copy of Thor's Asgardian palette — treat it as boilerplate you own);
- persists each setting through `SampleConfigProvider` (your own exported `ContentProvider`).

Need a richer flow (lists, app pickers, multiple pages)? Swap the manifest theme to
`@android:style/Theme.DeviceDefault.NoActionBar` and render a full-screen `Scaffold` instead — see
Thor's own [`thor-automation-extension`](https://github.com/trinadhthatakula/Thor-Extensions).

### 4. Declare the entry points
`app/src/main/AndroidManifest.xml` must point `thor.extension.class` at your implementation, bump the
API version to `2`, and export the config Activity (with the CONFIGURE intent-filter) + provider:

```xml
<application android:hasCode="true" android:label="My Extension">
    <meta-data android:name="thor.extension.class"
        android:value="com.valhalla.thor.ext.sample.SampleAutomationExtension" />
    <meta-data android:name="thor.extension.api.version" android:value="2" />

    <provider
        android:name=".SampleConfigProvider"
        android:authorities="com.valhalla.thor.ext.sample.config"
        android:exported="true" />

    <activity
        android:name=".SampleConfigActivity"
        android:exported="true"
        android:theme="@android:style/Theme.Translucent.NoTitleBar">
        <intent-filter>
            <action android:name="com.valhalla.thor.extension.action.CONFIGURE" />
            <category android:name="android.intent.category.DEFAULT" />
        </intent-filter>
    </activity>
</application>
```

> **Data-only extensions** (like `SampleDebloatExtension`, which implements `DebloatExtension` and
> returns `ExtensionDebloatItem`s) need **no** Activity or provider — just point
> `thor.extension.class` at the data class and drop the UI pieces.

### 5. Build & install
```bash
# Release (resolves thor-extension-api 3.0.0 from Maven Central). Supply a signing key (see below)
# to get an installable APK; without one the release APK assembles but is unsigned.
./gradlew :app:assembleRelease

# Or an installable debug build:
./gradlew :app:assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```
Open **Thor → Settings → Manage Extensions**, then tap your extension to open its config screen.

---

## Verifying your build

`thor-extension-api` is `compileOnly`, so **none** of its classes should appear in your APK:

```bash
# Should print nothing — the contract is NOT bundled:
$ANDROID_HOME/build-tools/*/dexdump app/build/outputs/apk/release/*.apk \
  | grep "Class descriptor" | grep "com/valhalla/thor/extension/api"
```

Asgard/Compose **will** appear (they are bundled by design — your Activity runs in its own process).

---

## Signing & Security

- **Debug builds of Thor** bypass signature checking so you can install and test extensions freely.
- **Release builds of Thor** require every loaded extension to be signed with the **exact same
  signing certificate** as Thor Core. To run a custom extension against a release build, sign it with
  the identical certificate.
- This template's `app/build.gradle.kts` reads a signing key from a gitignored `keystore.properties`
  (`keyAlias`, `keyPassword`, `storeFile`, `storePassword`) or `EXT_*` CI env vars. Without either,
  the release build still assembles but is left **unsigned**. **Never commit keys.**
