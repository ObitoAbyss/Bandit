# Keep Shizuku & HiddenApiBypass classes intact
-keep class rikka.shizuku.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn org.lsposed.hiddenapibypass.**

# Keep reflection targets & manifest components in Bandit
-keep class com.obitoabyss.bandit.telephony.** { *; }
-keep class com.obitoabyss.bandit.tile.** { *; }
-keep class com.obitoabyss.bandit.ui.MainActivity { *; }
