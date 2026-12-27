# Magma Player — ProGuard / R8 rules

# Media3 / ExoPlayer (consumer rules are bundled, keep session service entry points)
-keep class androidx.media3.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase

# Hilt generated classes are kept by their own consumer rules.

# Kotlin coroutines
-dontwarn kotlinx.coroutines.**
