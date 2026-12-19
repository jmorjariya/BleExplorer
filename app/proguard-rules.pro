# Nordic DFU library uses reflection-free code but keeps its service via the manifest.
-keep class no.nordicsemi.android.dfu.** { *; }
# Kotlin Serialization navigation routes.
-keepclassmembers @kotlinx.serialization.Serializable class com.example.bleexplorer.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
