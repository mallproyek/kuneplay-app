# Proguard / R8 rules for :app & :core modules
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, SourceFile, LineNumberTable

# Native P2P / QuickJS engines
-keep class com.nuvio.engine.** { *; }
-keep class com.quickjs.** { *; }
-keep class app.cash.quickjs.** { *; }

# Keep Media3 FFmpeg audio extension renderer constructor & class name for reflection and ordering checks
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Kotlinx Serialization (@Serializable models across app & core)
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.kuneplay.app.** { *; }
-keep class com.kuneplay.app.**$Companion { *; }
-keep class com.kuneplay.app.**$$serializer { *; }

# Keep Room Entities & DAOs
-keep @androidx.room.Entity class com.kuneplay.app.** { *; }
-keep @androidx.room.Dao interface com.kuneplay.app.** { *; }

# Keep Google Credentials / Play Services Identity flows cleanly under R8 minification
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.api.** { *; }
-keep class com.google.android.gms.common.** { *; }
-keep class com.google.android.gms.tasks.** { *; }

# Keep official open-core vault bridge loaded via reflection
-keep class com.kuneplay.app.official.** { *; }

# Keep crash reporting & feedback telemetry DTOs intact under R8 minification
-keep class com.kuneplay.app.core.telemetry.** { *; }

# Suppress benign OkHttp / Conscrypt /BouncyCastle / JSR-305 warnings
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
