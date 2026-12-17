# Keep rules are intentionally small because no reflection-based libraries are used
# for app logic. Add consumer rules for any future ML Kit / relay SDK integration.
-keepattributes *Annotation*, InnerClasses
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class **$$serializer { *; }
# Bundled sherpa-onnx JNI classes are looked up from native code by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
