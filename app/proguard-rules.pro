-keep class com.googlecode.tesseract.** { *; }
-dontwarn com.googlecode.leptonica.**
-keepclasseswithmembernames class * { native <methods>; }

# ONNX Runtime uses JNI to construct/call these classes by name
-keep class ai.onnxruntime.** { *; }
-keepclassmembers class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
