# Playvo Production ProGuard / R8 Rules
# Note: Jetpack, Room, Hilt, Firebase, Media3, Cast, and Coroutines
# supply their own consumer ProGuard rules via AARs.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Playo Room entities, @Keep models, and Application entry point
-keep @androidx.annotation.Keep class * { *; }
-keep class com.playvo.player.data.local.entity.** { *; }
-keep class com.playvo.player.MediaXApplication { *; }

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.playvo.player.**$$serializer { *; }
-keepclassmembers class com.playvo.player.** {
    *** Companion;
}
-keepclasseswithmembers class com.playvo.player.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Manifest-referenced Cast OptionsProvider
-keep class androidx.media3.cast.DefaultCastOptionsProvider { *; }

# SMBJ / MBassador event handlers & optional desktop JVM classes
-keep class net.engio.mbassy.** { *; }
-keepclassmembers class com.hierynomus.** {
    @net.engio.mbassy.listener.Handler *;
}
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn org.bouncycastle.**
-dontwarn net.i2p.crypto.eddsa.**
-dontwarn javax.el.**
-dontwarn javax.naming.**
-dontwarn javax.security.**
-dontwarn org.slf4j.**

# OkHttp / Okio / Conscrypt optional JVM dependencies
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
