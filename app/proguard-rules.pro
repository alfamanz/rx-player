# Proguard rules (minify disabled in release; keep rules for serialization if enabled later)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.salz.rxplayer.data.** { *; }
