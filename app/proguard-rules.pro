# Keep kotlinx.serialization serializers and generated classes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.handterminal.launcher.data.weather.**$$serializer { *; }
-keepclassmembers class com.handterminal.launcher.data.weather.** {
    *** Companion;
}
