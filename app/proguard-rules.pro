# VYLO ProGuard / R8 rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Gson models
-keep class com.vylo.downloader.provider.** { *; }
-keep class com.vylo.downloader.update.** { *; }
-keep class com.vylo.core.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Exceptions

# jump3r MP3 encoder
-keep class de.sciss.jump3r.** { *; }
-dontwarn de.sciss.jump3r.**

# youtubedl-android & FFmpeg (Seal engine)
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class com.yausername.common.** { *; }
-dontwarn com.fasterxml.jackson.**
