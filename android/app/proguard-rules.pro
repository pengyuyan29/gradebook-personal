-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# OkHttp / Okio optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep Android app package data models and BuildConfig
-keep class cn.gradebook.app.BuildConfig { *; }
-keep class cn.gradebook.app.data.** { *; }
