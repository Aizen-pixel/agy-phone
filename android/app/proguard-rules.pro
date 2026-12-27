# Keep Kotlinx Serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.agyphone.assistant.data.**$$serializer { *; }
-keepclassmembers class com.agyphone.assistant.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.agyphone.assistant.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Shizuku UserService and AIDL interfaces
-keep class com.agyphone.assistant.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }

# Keep Ktor CIO & coroutines
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
