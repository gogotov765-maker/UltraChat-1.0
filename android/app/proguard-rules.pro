# Retrofit / OkHttp
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.ultrachat.app.**$$serializer { *; }
-keepclassmembers class com.ultrachat.app.** { *** Companion; }
-keepclasseswithmembers class com.ultrachat.app.** { kotlinx.serialization.KSerializer serializer(...); }
