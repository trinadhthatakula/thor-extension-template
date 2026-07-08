# Thor sample extension R8/ProGuard rules.
#
# Thor loads the metadata/automation class by name (thor.extension.class meta-data + onTrigger), and
# launches the config Activity by Intent (ThorExtensionContract.ACTION_CONFIGURE). The config UI runs
# in THIS app's OWN process, so nothing crosses into Thor and normal Compose minification applies —
# only the name-referenced entry points must keep their names.

# --- Name-referenced entry points (keep name + members) ---
-keep class com.valhalla.thor.ext.sample.SampleAutomationExtension { *; }
-keep class com.valhalla.thor.ext.sample.SampleDebloatExtension { *; }
-keep class com.valhalla.thor.ext.sample.SampleConfigActivity { *; }
-keep class com.valhalla.thor.ext.sample.SampleConfigProvider { *; }
-keep class com.valhalla.thor.ext.sample.Config { *; }

# --- Provided at runtime, not packaged (compileOnly) — silence "missing class" warnings ---
# thor-extension-api is provided by Thor's process at runtime; never bundled.
-dontwarn com.valhalla.thor.extension.api.**
