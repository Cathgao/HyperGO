import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import dalvik.system.DexClassLoader;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Lets every feature of HyperGO look for its places in some version of an app, tries each way in hook/compat by itself,
 * and writes down what they find. Nothing is hooked, and the app is not installed. See check.py.
 */
public class CompatRunner {
    static final TreeSet<String> found = new TreeSet<>();
    static String feature = "";

    static String name(Class<?> c) { return c.getTypeName(); }

    static String sign(Executable e) {
        StringBuilder s = new StringBuilder(name(e.getDeclaringClass())).append(e instanceof Constructor ? ".<init>" : "." + e.getName()).append('(');
        for (Class<?> p : e.getParameterTypes()) s.append(name(p)).append(',');
        if (s.charAt(s.length() - 1) == ',') s.setLength(s.length() - 1);
        return s.append(')').append(e instanceof Method ? name(((Method) e).getReturnType()) : "").toString();
    }

    static class Framework implements InvocationHandler {
        final String apk, lib;
        Framework(String apk, String lib) { this.apk = apk; this.lib = lib; }
        public Object invoke(Object self, Method m, Object[] a) throws Throwable {
            switch (m.getName()) {
                case "hook": return builder((Executable) a[0]);
                case "hookClassInitializer": found.add(feature + "\thook\t" + name((Class<?>) a[0]) + ".<clinit>"); return builder(null);
                case "getRemotePreferences": return Proxy.newProxyInstance(CompatRunner.class.getClassLoader(), new Class<?>[]{SharedPreferences.class}, new Prefs());
                case "getModuleApplicationInfo": ApplicationInfo i = new ApplicationInfo(); i.sourceDir = apk; i.nativeLibraryDir = lib; i.packageName = "com.eggfine.hypergo"; return i;
                case "openRemoteFile": throw new FileNotFoundException();
                case "getApiVersion": return 102;
                case "listRemoteFiles": return new String[0];
                case "getFrameworkName": case "getFrameworkVersion": return "compat";
                case "log": return null;
                case "deoptimize": return true;
                case "hashCode": return System.identityHashCode(self);
                case "equals": return self == a[0];
                case "toString": return "compat";
            }
            return empty(m.getReturnType());
        }
        Object builder(final Executable e) {
            final String[] id = {""};
            return Proxy.newProxyInstance(CompatRunner.class.getClassLoader(), new Class<?>[]{XposedInterface.HookBuilder.class}, (self, m, a) -> {
                if (m.getName().equals("setId")) id[0] = (String) a[0];
                if (!m.getName().equals("intercept")) return m.getReturnType() == String.class ? "" : self;
                if (e != null) found.add(feature + "\thook\t" + id[0] + "\t" + sign(e));
                return Proxy.newProxyInstance(CompatRunner.class.getClassLoader(), new Class<?>[]{XposedInterface.HookHandle.class}, (s, n, b) ->
                    n.getName().equals("getExecutable") ? e : n.getName().equals("getId") ? id[0] : n.getName().equals("hashCode") ? (Object) System.identityHashCode(s) : n.getName().equals("equals") ? (Object) (s == b[0]) : null);
            });
        }
    }

    /** Everything is switched on, and the rest is as it comes. */
    static class Prefs implements InvocationHandler {
        public Object invoke(Object self, Method m, Object[] a) {
            switch (m.getName()) {
                case "getBoolean": return true;
                case "getString": case "getInt": case "getLong": case "getFloat": case "getStringSet": return a[1];
                case "getAll": return new HashMap<String, Object>();
                case "contains": return false;
                case "hashCode": return System.identityHashCode(self);
                case "equals": return self == a[0];
            }
            return empty(m.getReturnType());
        }
    }

    static Object get(Object o, String name) throws Exception { return call(o, name); }

    static Object call(Object o, String name, Object... args) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            for (Method m : c.getDeclaredMethods())
                if (m.getName().equals(name) && m.getParameterCount() == args.length && !m.isBridge() && !Modifier.isAbstract(m.getModifiers())) {
                    m.setAccessible(true);
                    try {
                        return m.invoke(o, args);
                    } catch (InvocationTargetException e) {
                        return "error: " + e.getCause();
                    }
                }
        throw new NoSuchMethodException(o.getClass() + "." + name);
    }

    static String show(Object o) {
        if (o instanceof Method) return sign((Method) o);
        if (o instanceof Class) return name((Class<?>) o);
        if (!(o instanceof List)) return o == null ? "-" : o.toString();
        TreeSet<String> all = new TreeSet<>();
        for (Object x : (List<?>) o) all.add(show(x));
        return String.join(" ", all);
    }

    static Object empty(Class<?> t) { return t == boolean.class ? (Object) false : t == int.class ? (Object) 0 : t == long.class ? (Object) 0L : null; }

    public static class Fake extends XposedModule { }

    // module.apk libDir out package version appFiles parentFiles
    public static void main(String[] a) throws Throwable {
        Looper.prepareMainLooper();
        ClassLoader own = CompatRunner.class.getClassLoader();
        XposedModule module = new Fake();
        Object fw = Proxy.newProxyInstance(own, new Class<?>[]{XposedInterface.class}, new Framework(a[0], a[1]));
        module.attachFramework((XposedInterface) fw, () -> { });
        Class<?> storeCls = own.loadClass("com.eggfine.hypergo.hook.core.HookConfigStore");
        Object store = storeCls.getConstructor(XposedModule.class).newInstance(module);
        storeCls.getMethod("init").invoke(store);
        String pkg = a[3];
        boolean system = pkg.equals("system");
        ClassLoader parent = new DexClassLoader(a[6], null, null, Looper.class.getClassLoader());
        ClassLoader host = new DexClassLoader(a[5], null, null, parent);
        Class<?> regCls = own.loadClass("com.eggfine.hypergo.hook.HookRegistry");
        Object reg = regCls.getField("INSTANCE").get(null);
        List<?> list = (List<?>) (system ? regCls.getMethod("system").invoke(reg) : regCls.getMethod("of", String.class).invoke(reg, pkg));
        Class<?> strategy = own.loadClass("com.eggfine.hypergo.hook.core.HookStrategy");
        Class<?> cacheCls = own.loadClass("com.eggfine.hypergo.hook.core.DexKitCacheManager");
        Object cache = cacheCls.getField("INSTANCE").get(null);
        cacheCls.getMethod("beginPackage", XposedModule.class, String.class, String.class, ClassLoader.class, boolean.class, int.class)
            .invoke(cache, module, pkg, system ? null : a[5], host, false, 0);
        for (Object s : list) {
            feature = (String) strategy.getMethod("getId").invoke(s);
            try {
                strategy.getMethod("install", XposedModule.class, ClassLoader.class, storeCls).invoke(s, module, host, store);
            } catch (InvocationTargetException t) {
                found.add(feature + "\tfailed\t" + t.getCause());
            }
        }
        feature = "";
        Class<?> allCls = own.loadClass("com.eggfine.hypergo.hook.compat.Targets");
        for (Object app : (List<?>) allCls.getMethod("getAll").invoke(allCls.getField("INSTANCE").get(null))) {
            if (!pkg.equals(get(app, "getApp"))) continue;
            List<?> versions = (List<?>) get(app, "getVersions");
            if (!versions.contains(a[4])) found.add("unlisted");
            for (Object target : (List<?>) get(app, "getTargets")) {
                String key = (String) get(target, "getKey");
                found.add("target\t" + key + "\t" + show(call(target, "find", host)));
                int i = 0;
                for (Object way : (List<?>) get(target, "getWays")) {
                    boolean needed = (Boolean) call(get(way, "getOn"), "covers", a[4], versions);
                    found.add("way\t" + key + "\t" + i++ + "\t" + get(way, "getKind") + "\t" + needed + "\t" + get(way, "getWhat") + "\t" + show(call(target, "probe", way, host)));
                }
            }
        }
        cacheCls.getMethod("endPackage").invoke(cache);
        try (PrintWriter w = new PrintWriter(a[2], "UTF-8")) { for (String l : found) w.println(l); }
        System.out.println(pkg + " features=" + list.size() + " lines=" + found.size());
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
