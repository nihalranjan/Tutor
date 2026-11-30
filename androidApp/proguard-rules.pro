# JNI entry points and the callback interface are looked up by name from native code.
-keep class app.tutor.core.llm.LlamaNative { *; }
-keep interface app.tutor.core.llm.TokenSink { *; }
-keepclassmembers class * implements app.tutor.core.llm.TokenSink { boolean onPiece(java.lang.String); }
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class ** { *** Companion; *** serializer(...); }
-dontwarn org.slf4j.**
