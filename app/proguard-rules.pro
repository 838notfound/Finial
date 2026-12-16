# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.finial.clock.**$$serializer { *; }
-keepclassmembers class com.finial.clock.** {
    *** Companion;
}
-keepclasseswithmembers class com.finial.clock.** {
    kotlinx.serialization.KSerializer serializer(...);
}
