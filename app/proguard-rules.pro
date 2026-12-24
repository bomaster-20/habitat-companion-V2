# ProGuard / R8 rules for Habitat Companion
# Keeps only reflection, Binder/AIDL, serialization, and manifest entry points so R8 can shrink aggressively.

# Curbox AIDL Binder IPC interfaces & generated Stub/Proxy classes (frozen v7 contract)
-keep interface neth.iecal.curbox.api.** { *; }
-keep class neth.iecal.curbox.api.** { *; }

# Official Shizuku-API 13.1.5 Binder provider & UserService constructor invoked via reflection
-keep class rikka.shizuku.** { *; }
-keep class com.habitat.companion.core.shizuku.ShizukuUserService { <init>(...); }

# Manifest entry points (instantiated by Android framework) & WorkManager worker constructor
-keep class com.habitat.companion.app.HabitatCompanionApp { <init>(); }
-keep class com.habitat.companion.app.MainActivity { <init>(); }
-keep class com.habitat.companion.core.curbox.CurboxUnlockConditionActivity { <init>(); }
-keep class com.habitat.companion.core.curbox.PassExpiryReceiver { <init>(); }
-keep class com.habitat.companion.core.runtime.FocusSessionForegroundService { <init>(); }
-keep class com.habitat.companion.core.runtime.SyncWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# Kotlinx Serialization (narrow keep rules preserving Companion & generated $$serializer classes)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.habitat.companion.**$$serializer { *; }
-keepclassmembers class com.habitat.companion.** {
    *** Companion;
}
-keepclasseswithmembers class com.habitat.companion.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Google Identity AuthorizationClient (Google Tasks API v1 + Drive appDataFolder OAuth)
-keep class com.google.android.gms.auth.** { *; }
-dontwarn com.google.android.gms.common.**

# Preserve sanitized SourceFile & line numbers for crash stacktraces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile