# Add project specific ProGuard rules here.
# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gasocuenca.app.data.remote.**$$serializer { *; }
-keepclassmembers class com.gasocuenca.app.data.remote.** {
    *** Companion;
}
-keepclasseswithmembers class com.gasocuenca.app.data.remote.** {
    kotlinx.serialization.KSerializer serializer(...);
}
