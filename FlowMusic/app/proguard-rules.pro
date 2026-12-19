-dontobfuscate
-keepattributes SourceFile,LineNumberTable
-keepattributes Exceptions, InnerClasses
-keepattributes Signature
-keepattributes *Annotation*

-keep class * implements com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

-keep class io.github.aedev.flowmusic.data.model.** { *; }
-keep class io.github.aedev.flowmusic.data.lyrics.** { *; }
-keep class io.github.aedev.flowmusic.innertube.models.** { *; }
-keep class meow.nyx.quackjs.** { *; }

# Keep kotlinx.serialization serializers & companions
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.aedev.flowmusic.**$$serializer { *; }
-keepclassmembers class io.github.aedev.flowmusic.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.aedev.flowmusic.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Media3 / ExoPlayer classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

-dontwarn io.ktor.**
-dontwarn org.brotli.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
-dontwarn java.beans.**
