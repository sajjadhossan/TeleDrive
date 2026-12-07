# TeleDrive Production R8 / ProGuard Rules (v12.16)
-keep class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**

-keep class com.teledrive.app.model.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

-dontwarn androidx.media3.**
-dontwarn coil.**
