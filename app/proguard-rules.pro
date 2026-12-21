# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dex.dw.**$$serializer { *; }
-keepclassmembers class com.dex.dw.** {
    *** Companion;
}
-keepclasseswithmembers class com.dex.dw.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Vosk speech recognition (JNA)
-keep class com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**

# MediaPipe LLM (JNI)
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
