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

# Keep Firestore wire models and @Keep annotated classes for R8 minification
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}
-keep class com.example.model.** { *; }

# Keep Coroutines DebugProbes/FastServiceLoader intact
-dontwarn kotlinx.coroutines.debug.**
-keepclassmembers class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
