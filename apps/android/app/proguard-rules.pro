# Keep kotlinx.serialization generated serializers for our protocol/layout models.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class com.universalgamepad.app.net.** {
    *** Companion;
}
-keepclasseswithmembers class com.universalgamepad.app.layout.** {
    *** Companion;
}
-if interface * { @kotlinx.serialization.Serializable *; }
-keep,includedescriptorclasses class <1>$$serializer {
    *** serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keep,includedescriptorclasses class <1>$$* {
    *** serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keep,includedescriptorclasses class <1> {
    public static <1> INSTANCE;
    *** serializer(...);
}
