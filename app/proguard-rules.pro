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

# Preserve config store & models accessed via ReflectHelper.getFieldValue in hook strategies
-keep class com.eggfine.hypergo.hook.core.HookConfigStore { *; }
-keep class com.eggfine.hypergo.hook.core.SystemModulesConfig { *; }
-keep class com.eggfine.hypergo.hook.core.FrameworkCoreConfig { *; }
-keep class com.eggfine.hypergo.hook.core.StatusBarConfig { *; }

# Retain source file & line numbers for coded LSPosed diagnostic logs
-keepattributes SourceFile,LineNumberTable
