# Add project specific ProGuard rules here.
# Keep kotlinx.serialization generated serializers for TranslationResult and Gemini payloads.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.onetouch.translator.network.**$$serializer { *; }
-keepclassmembers class com.onetouch.translator.network.** {
    *** Companion;
}
-keepclasseswithmembers class com.onetouch.translator.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}
