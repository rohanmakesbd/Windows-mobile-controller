# androidx.security:security-crypto pulls in Google Tink, which references
# javax.annotation.Nullable / javax.annotation.concurrent.GuardedBy (JSR-305)
# at compile time but never actually needs them at runtime. Without these
# -dontwarn lines, R8 in full/release mode treats the missing classes as a
# hard error ("Missing classes detected while running R8") and the release
# build fails, even though the app never calls the annotated code paths.
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy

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
