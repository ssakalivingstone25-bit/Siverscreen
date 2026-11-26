# =====================================================================
# SilverScreen R8 Obfuscation & Hardening Rules
# =====================================================================

# Flatten and obfuscate non-kept package hierarchies and strip source file metadata
-repackageclasses 's'
-allowaccessmodification
-renamesourcefileattribute SourceFile

# Remove verbose/debug/info log statements in release builds to strip internal hints
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Preserve @Keep annotated DTOs, fields, and constructors (Firestore, R2, etc.)
-keep,allowobfuscation @interface androidx.annotation.Keep
-keep @androidx.annotation.Keep class * {
    <init>(...);
    <fields>;
    <methods>;
}
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve Firestore @IgnoreExtraProperties data classes and getter/setter reflection
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * {
    <init>(...);
    <fields>;
    public <methods>;
}
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
}

# Preserve Media3 Cast options provider referenced by string in AndroidManifest.xml
-keep class androidx.media3.cast.DefaultCastOptionsProvider { *; }
-keep class * implements com.google.android.gms.cast.framework.OptionsProvider {
    public <init>(...);
}

# Preserve manifest-declared Android components
-keep public class com.example.SilverScreenApplication { *; }
-keep public class com.example.MainActivity { *; }
-keep public class * extends android.app.Service { *; }
-keep public class * extends android.app.job.JobService { *; }
-keep public class * extends android.content.BroadcastReceiver { *; }
