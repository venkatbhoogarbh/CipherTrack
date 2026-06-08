# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# This is the configuration file for R8, the new code shrinker from Google.

# SQLCipher - Keep all SQLCipher classes
-keep class net.sqlcipher.** { *; }
-keep interface net.sqlcipher.** { *; }
-dontwarn net.sqlcipher.**

# Room Database
-keep class androidx.room.** { *; }
-keep interface androidx.room.** { *; }
-dontwarn androidx.room.**

# Keep your app's database classes
-keep class com.venkatbhoogarbh.CipherTrack.AppDatabase { *; }
-keep class com.venkatbhoogarbh.CipherTrack.DatabaseBackupUtil { *; }
-keep class com.venkatbhoogarbh.CipherTrack.DatabaseKeyManager { *; }
-keep class com.venkatbhoogarbh.CipherTrack.** { *; }

# Gson - Keep transaction/data classes
-keep class com.venkatbhoogarbh.CipherTrack.data.** { *; }
-keep class com.venkatbhoogarbh.CipherTrack.model.** { *; }

# Security/Crypto
-keep class javax.crypto.** { *; }
-keep class java.security.** { *; }

# Please add these rules to your existing keep rules in order to suppress warnings.
# This is generated automatically by the Android Gradle plugin.
-dontwarn com.google.auto.value.AutoValue$Builder
-dontwarn com.google.auto.value.AutoValue

-keep class com.venkatbhoogarbh.CipherTrack.MainActivity
-keepclassmembers class com.venkatbhoogarbh.CipherTrack.MainActivity {
    *;
}

-keepclassmembers class * extends android.app.Activity {
    public void *(android.view.View);
}

-keep class **.R$id { *; }
-keep class **.R$layout { *; }