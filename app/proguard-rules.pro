# Shrink only: extensions are separate APKs that reflectively use the host's classes.
-dontobfuscate
-dontoptimize
-ignorewarnings
-dontwarn **

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault,SourceFile,LineNumberTable
-keep class kotlin.Metadata { *; }

# Everything Aniyomi extensions are compiled against (the host provides it at runtime).
-keep class eu.kanade.** { *; }
-keep interface eu.kanade.** { *; }
-keep class tachiyomi.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
-keep interface kotlinx.** { *; }
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }
-keep class org.jsoup.** { *; }
-keep class uy.kohesive.** { *; }
-keep class rx.** { *; }
-keep class androidx.preference.** { *; }
-keep class androidx.core.** { *; }
-keep class androidx.appcompat.** { *; }
-keep class app.cash.quickjs.** { *; }
-keep class fi.iki.elonen.** { *; }
-keep class com.github.gpanther.** { *; }
-keep class com.squareup.** { *; }

# Native / JNI players.
-keep class is.xyz.mpv.** { *; }
-keep class com.arthenica.** { *; }
-keep class com.jmir1.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Injekt resolves types through generic signatures of TypeReference subclasses.
-keep class * extends uy.kohesive.injekt.api.TypeReference { *; }
