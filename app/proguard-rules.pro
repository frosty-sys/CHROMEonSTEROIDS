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

# smbj & net.engio.mbassy reference desktop Java GSS/Kerberos/EL/JNDI classes not present on Android
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.auth.**
-dontwarn javax.el.**
-dontwarn javax.naming.**
-dontwarn org.bouncycastle.**

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep WebView JavaScript bridge methods and sandboxed runtime types
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.frostysys.runtime.RnaAppManifest { *; }
-keep class com.frostysys.runtime.RnaCapabilityBridge { *; }
-keep @androidx.annotation.Keep class com.frostysys.runtime.** { *; }

# Keep smbj & mbassy reflective event handlers and protocol/crypto classes
-keep @net.engio.mbassy.listener.Listener class * { *; }
-keepclassmembers class * {
    @net.engio.mbassy.listener.Handler *;
}
-keep class net.engio.mbassy.** { *; }
-keep class com.hierynomus.smbj.** { *; }
-keep class com.hierynomus.protocol.** { *; }
-keep class com.hierynomus.msdtyp.** { *; }
-keep class com.hierynomus.msfscc.** { *; }
-keep class com.hierynomus.mssmb.** { *; }
-keep class com.hierynomus.mssmb2.** { *; }
-keep class com.hierynomus.security.bc.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }

# Keep crash line numbers and prevent R8 from stripping WebKit/OkHttp/bridge/model internals
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keep class com.frostysys.chrome.model.** { *; }
-keep class com.frostysys.chrome.util.KeystoreCrypto { *; }
-keep class com.frostysys.chrome.ext.ExtensionBackgroundHost { *; }
-keep class com.frostysys.chrome.ext.ExtensionBackgroundHost$* { *; }
-keep class com.frostysys.chrome.ui.ExtensionPopupDialog { *; }
-keep class com.frostysys.chrome.ui.ExtensionPopupDialog$* { *; }
-keep class androidx.webkit.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# Dual-engine GeckoView bridge (loaded reflectively on API 26+ gecko builds)
-keep class com.frostysys.chrome.engine.BrowserEngineManager { *; }
-keep class com.frostysys.chrome.engine.GeckoEngineImpl { *; }
-keep class com.frostysys.chrome.engine.GeckoEngineImpl$* { *; }
-keep class org.mozilla.geckoview.** { *; }
-dontwarn org.mozilla.geckoview.**

