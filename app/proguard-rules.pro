# The speech engine's native code looks its Kotlin classes and fields up by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# The code is public, and a debug log is of use only with the real names in it.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
