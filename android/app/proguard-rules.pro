# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.openjarvis.android.data.model.**$$serializer { *; }
-keepclassmembers class io.openjarvis.android.data.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class io.openjarvis.android.data.api.**$$serializer { *; }
-keepclassmembers class io.openjarvis.android.data.api.** {
    *** Companion;
}
-dontwarn okhttp3.**
-dontwarn okio.**
