# Keep Room, Media3, and AudioFX classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class com.xanderai.lumaplayer.data.local.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# Keep Coil image/video decoders and ProfileInstaller receivers
-keep class coil.decode.VideoFrameDecoder** { *; }
-keep class androidx.profileinstaller.** { *; }
