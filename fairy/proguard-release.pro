# Release R8: conservative keep rules validated in the Models R8 test candidates.
-dontobfuscate
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class ru.nanospora.fairykeyboard.** { *; }
-keep class ru.govorun.** { *; }
-keep class com.product.ui.** { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class org.pytorch.** { *; }
-keep class com.facebook.jni.** { *; }
-keep class com.facebook.soloader.** { *; }
-keepclasseswithmembers,includedescriptorclasses class * { native <methods>; }
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }

