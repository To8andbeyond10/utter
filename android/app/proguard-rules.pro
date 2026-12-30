# ClariFi release keep rules. ONNX Runtime, C2PA and ML Kit load native code and
# reflective entry points that R8 would otherwise strip or rename.

-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions

# JNI
-keepclasseswithmembernames class * {
    native <methods>;
}

# ONNX Runtime (Detectra)
-keep class ai.onnxruntime.** { *; }
-keep class com.microsoft.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# C2PA Android / UniFFI
-keep class org.contentauth.c2pa.** { *; }
-keep class uniffi.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn org.contentauth.c2pa.**
-dontwarn uniffi.**
-dontwarn java.awt.**

# ML Kit on-device Latin OCR
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# App services started by class name from the manifest
-keep class com.clarifi.mobile.** { *; }
