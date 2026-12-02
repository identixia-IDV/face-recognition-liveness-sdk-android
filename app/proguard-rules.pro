# The engine resolves these through JNI; keep them whole.
-keep class com.identixia.facefullsdk.** { *; }
-keep class ixfacecore.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
