# ============================================================
# app/proguard-rules.pro
# ============================================================

# DADB (Adb Client)
-keep class dadb.** { *; }
-dontwarn dadb.**

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# JNA / Native libraries
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.* { public *; }

# OkHttp / Retrofit (If we use network calls for AI in the future)
-keepattributes Signature
-keepattributes *Annotation*
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**

# Compose
-keepclassmembers class ** {
    @androidx.compose.runtime.Composable <methods>;
}

# Custom classes
-keep class com.guardian.adbnavigator.core.TacticalResponse { *; }
-keep class com.guardian.adbnavigator.core.AdbConnectionManager$State** { *; }
