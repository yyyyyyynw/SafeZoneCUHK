# Retrofit + Gson：保留泛型與 annotation，並保留資料模型欄位名稱
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

# Gson 以反射建立資料模型，欄位名稱不可被混淆
-keep class com.example.safezonecuhk.model.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Firebase Messaging
-keep class com.google.firebase.messaging.** { *; }

# 保留行號，方便查看 crash 的 stack trace
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
