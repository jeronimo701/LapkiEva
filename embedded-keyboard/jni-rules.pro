# ExecuTorch constructs fbjni's HybridData and accesses its destructor and pointer through JNI.
-keep class com.facebook.jni.** { *; }
-keep class org.pytorch.executorch.Module { *; }

# JNI model entry points have fixed upstream class names.
-keep class ru.govorun.keyboard.suggestions.ContextualPrefixNative { *; }
