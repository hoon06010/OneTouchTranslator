# Add project specific ProGuard rules here.
# Keep kotlinx.serialization generated serializers for TranslationResult and Upstage Solar payloads.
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
-keep,includedescriptorclasses class com.onetouch.translator.model.**$$serializer { *; }
-keepclassmembers class com.onetouch.translator.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.onetouch.translator.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.onetouch.translator.data.**$$serializer { *; }
-keepclassmembers class com.onetouch.translator.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.onetouch.translator.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.onetouch.translator.vision.**$$serializer { *; }
-keepclassmembers class com.onetouch.translator.vision.** {
    *** Companion;
}
-keepclasseswithmembers class com.onetouch.translator.vision.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# LiteRT-LM and LiteRT native JNI code looks up these classes and methods by name.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
