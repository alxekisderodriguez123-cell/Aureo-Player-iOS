# Keep Room, Media3, and AudioFX classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class com.xanderai.lumaplayer.data.local.** { *; }
-keep class com.xanderai.lumaplayer.data.backup.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# Keep Coil image/video decoders and ProfileInstaller receivers
-keep class coil.decode.VideoFrameDecoder** { *; }
-keep class androidx.profileinstaller.** { *; }

# Keep Google Identity / Credential Manager / Auth & WorkManager
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.credentials.** { *; }
-keep class androidx.work.** { *; }
-dontwarn com.google.android.gms.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# Keep YouTube WebView JavascriptInterface bridge methods
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.xanderai.lumaplayer.ui.screens.YouTubeIFrameJsBridge { *; }

# Keep Firebase AI Logic, App Check, Play Integrity & kotlinx.serialization metadata needed in Release R8
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeParameterAnnotations
-keep class kotlin.Metadata { *; }
-keep class com.google.firebase.ai.** { *; }
-keep class * extends com.google.firebase.ai.type.FirebaseAIException { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.firebase.appcheck.interop.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.android.play.core.integrity.** { *; }
-keep @kotlinx.serialization.Serializable class * { *; }
-keep class kotlinx.serialization.json.** { *; }
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
    kotlinx.serialization.KSerializer $$serializer(...);
}
-keep class kotlinx.serialization.internal.** { *; }
-keepnames class io.ktor.client.**
-keep class io.ktor.client.engine.okhttp.** { *; }
-keep class io.ktor.client.engine.android.** { *; }
-keep class io.ktor.client.plugins.** { *; }
-keep class io.ktor.serialization.** { *; }
-keep class io.ktor.http.** { *; }
-keep class io.ktor.util.** { *; }
-keep class com.xanderai.lumaplayer.data.ai.** { *; }
-dontwarn com.google.firebase.**
-dontwarn io.ktor.**
-dontwarn kotlinx.serialization.**
-dontwarn com.google.android.play.core.integrity.**
