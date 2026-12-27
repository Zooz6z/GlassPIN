-keep class com.zeyad.glasspin.xposed.** { *; }
-keep class com.zeyad.glasspin.prefs.** { *; }
-keep class com.zeyad.glasspin.ui.** { *; }
-dontwarn de.robv.android.xposed.**

-keepclassmembers class com.zeyad.glasspin.MainActivity {
    public boolean isModuleActive();
}
