# Official libxposed API 102 & module entrypoint (must match META-INF/xposed/java_init.list)
-dontwarn io.github.libxposed.api.**
-dontwarn io.github.libxposed.annotation.**
-keep public class com.eggfine.hypergo.hook.HyperGoModuleEntry { *; }
-keep public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
    public <methods>;
}
-keep class * implements io.github.libxposed.api.XposedInterface$Hooker { *; }

# libxposed service IPC & AIDL bindings
-keep class io.github.libxposed.service.** { *; }

# DexKit JNI & FlatBuffers bridge classes
-keep class org.luckypray.dexkit.** { *; }

# Preserve HookStrategy implementation names for diagnostics & verification while allowing R8 shrinking
-keepnames class * implements com.eggfine.hypergo.hook.core.HookStrategy

# PostGuard finds out from a stack trace whose task failed. R8 merges the lambdas of all files into a few
# classes, so what they do has to stay in the class it was written in, and that needs its name.
-keepnames class com.eggfine.hypergo.hook.**
-keepclassmembers,allowshrinking,allowobfuscation class com.eggfine.hypergo.hook.** { *** *$lambda$*(...); }

# Retain source file & line numbers for coded LSPosed diagnostic logs
-keepattributes SourceFile,LineNumberTable

# Loaded a second time with the class loader of HyperOS's control centre, by name (see BridgeLoader)
-keep class com.eggfine.hypergo.ccapi.** { *; }
# The classes in their signatures have to keep their names as well, or they would not be those of the control centre.
-keep,includedescriptorclasses class com.eggfine.hypergo.ccbridge.** { *; }
-dontwarn androidx.recyclerview.**
-dontwarn miui.systemui.**
-dontwarn miuix.animation.**

# Android keeps what an open page remembers over an update of HyperGO, and with it the names of these classes.
# With another name the app would end at once when it is opened again.
-keepnames class androidx.compose.** implements android.os.Parcelable
-keepnames enum androidx.compose.**
