# Vexel R8 / ProGuard keep rules

# Keep Moshi @JsonClass DTOs and their KSP-generated *JsonAdapter classes
# (Moshi resolves <ClassName>JsonAdapter reflectively by class name)
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.example.data.network.**JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keepclassmembers class com.example.data.network.*Dto { *; }

# Keep Kotlinx Serialization @Serializable routes and models (Navigation Compose)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.example.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.ui.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.data.model.**$$serializer { *; }
-keepclassmembers class com.example.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep WorkManager Worker classes instantiated via reflection
-keep class com.example.worker.** { *; }

# Keep Retrofit service interfaces
-keep,allowobfuscation,allowshrinking interface com.example.data.network.V2exPublicApiService
-keep,allowobfuscation,allowshrinking interface com.example.data.network.Sov2exApiService

# Suppress harmless optional-dependency warnings from OkHttp / Jsoup
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
