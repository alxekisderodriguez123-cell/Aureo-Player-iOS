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

# Keep Firebase AI Logic & App Check serialization and model classes
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.xanderai.lumaplayer.data.ai.** { *; }
-dontwarn com.google.firebase.**
