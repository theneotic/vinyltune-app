# Project specific ProGuard & R8 Optimization Rules for Vinylogue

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
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers class kotlinx.coroutines.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}

# Android AudioFX & Native JNI Handlers
-keep class android.media.audiofx.** { *; }
-dontwarn android.media.audiofx.**

# OkHttp & DoH Rules
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }

# Timber Logging Preservation
-keep class timber.log.** { *; }
