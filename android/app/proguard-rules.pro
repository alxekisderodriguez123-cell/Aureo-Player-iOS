# Keep Room, Media3, and AudioFX classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class com.xanderai.lumaplayer.data.local.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }
