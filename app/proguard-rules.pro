# Keep Room entities and DAOs
-keep class io.directdl.manager.app.data.** { *; }

# Keep JavascriptInterface bridge used by BrowserScreen WebView
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Keep WorkManager worker constructor
-keep class io.directdl.manager.app.download.FileDownloadWorker { *; }

# OkHttp / Media3 / Compose warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
