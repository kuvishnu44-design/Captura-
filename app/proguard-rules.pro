# Captura Studio R8 / ProGuard Configuration
# Stack trace de-obfuscation (upload mapping.txt to Google Play Console)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Entry points & Android components
-keep public class com.brand.screenrec.CapturaApp
-keep public class com.brand.screenrec.MainActivity
-keep public class * extends android.app.Service
-keep public class * extends android.service.quicksettings.TileService
-keep public class * extends android.app.Activity

# Hilt / Dagger DI
-keepclassmembers class * {
    @javax.inject.* <fields>;
    @javax.inject.* <init>(...);
    @dagger.hilt.* <methods>;
}
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Kotlinx Serialization DTOs (SettingsBackupCodec + Navigation routes)
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.brand.screenrec.settings.**$$serializer { *; }
-keep,includedescriptorclasses class com.brand.screenrec.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.brand.screenrec.settings.** {
    *** Companion;
}
-keepclassmembers class com.brand.screenrec.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}

# Room Database, Entities, DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Media3 (ExoPlayer, Transformer, Effect)
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# CameraX (Facecam Offscreen Source)
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class androidx.camera.core.** { *; }
-keep class androidx.camera.lifecycle.** { *; }
-dontwarn androidx.camera.**

# MediaCodec / MediaFormat / Hardware Encoder Inspection & EGL
-keepclassmembers class android.media.MediaCodecInfo$VideoCapabilities { *; }
-keepclassmembers class android.media.MediaCodecInfo$EncoderCapabilities { *; }
-keepclassmembers class android.media.MediaFormat { *; }
-keep class com.brand.screenrec.recorder.engine.** { *; }
-keep class com.brand.screenrec.recorder.capabilities.** { *; }

# WorkManager + HiltWorker
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.CoroutineWorker
-keep class * extends androidx.work.InputMerger
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Kotlin Coroutines
-dontwarn kotlinx.coroutines.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
