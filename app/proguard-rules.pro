-keep class libv2ray.** { *; }
-keep class go.** { *; }
-keep class com.falconvpn.app.** { *; }
-dontwarn libv2ray.**
-dontwarn go.**
-keepattributes *Annotation*
-keepclassmembers class * {
    native <methods>;
}
