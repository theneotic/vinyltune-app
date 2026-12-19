# Project specific ProGuard & R8 Optimization Rules for Vinyltune

# Preserve JNI / native method names & classes
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep class com.theneotic.vinyltune.core.audio.bitperfect.** { *; }
-keep class com.theneotic.vinyltune.core.audio.dsd.** { *; }
-keep class com.theneotic.vinyltune.core.audio.loopmix.** { *; }
-keep class com.theneotic.vinyltune.core.audio.smart.** { *; }

# Native Entry Points & WebView JS Bridges
-keep class com.theneotic.vinyltune.MainActivity { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# QuickJS (.arch plugin host)
-keep class com.dokar.quickjs.** { *; }
-dontwarn com.dokar.quickjs.**

# Room Database Preservation
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Media3 & ExoPlayer Reflection Rules
-keep class androidx.media3.common.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-dontwarn androidx.media3.**

# Kotlin Coroutines & Serialization
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class kotlinx.coroutines.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kotlin.enums.** { *; }
-if @kotlinx.serialization.Serializable enum class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.theneotic.vinyltune.**$$serializer { *; }
-keep,includedescriptorclasses class com.my.kizzy.**$$serializer { *; }
-dontwarn kotlinx.serialization.**

# Ktor / OkHttp / DoH / Networking
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.ktor.**
-keep class okhttp3.** { *; }
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# SMBJ / NewPipeExtractor / Jsoup / Protobuf / ZXing / RE2J
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn org.schabi.newpipe.**
-dontwarn org.mozilla.javascript.**
-dontwarn org.jsoup.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.re2j.**
-dontwarn org.slf4j.**
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keep class com.my.kizzy.** { *; }
-keep class io.ktor.client.engine.okhttp.** { *; }

# Android AudioFX & WorkManager & Glance
-keep class android.media.audiofx.** { *; }
-dontwarn android.media.audiofx.**
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.CoroutineWorker
-keep class * extends androidx.work.ListenableWorker
-keep class androidx.glance.** { *; }
-dontwarn androidx.glance.**

# ONNX Runtime excluded from phone-only APK until VocalTracker ML is wired
-dontwarn ai.onnxruntime.**

# Core InnerTubeX (core-main) DTOs, serializers & clients (L7)
-keep class com.theneotic.vinyltune.data.innertube.core.** { *; }
-keep,includedescriptorclasses class com.theneotic.vinyltune.data.innertube.core.**$$serializer { *; }
-dontwarn com.theneotic.vinyltune.data.innertube.core.**

# Timber Logging Preservation
-keep class timber.log.** { *; }
