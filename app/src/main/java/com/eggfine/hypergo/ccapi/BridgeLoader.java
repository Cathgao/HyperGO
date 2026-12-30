package com.eggfine.hypergo.ccapi;

import dalvik.system.PathClassLoader;

/**
 * Loads the classes of `ccbridge` so that they can extend classes of HyperOS's control centre, which the loader of this
 * module does not know. They meet the rest of the module only through the interfaces in this package.
 */
public final class BridgeLoader extends PathClassLoader {
    private static final String BRIDGE = "com.eggfine.hypergo.ccbridge.";
    private static final String API = "com.eggfine.hypergo.ccapi.";

    public BridgeLoader(String apk, ClassLoader plugin, ClassLoader module) {
        super(apk, new Parent(plugin, module));
    }

    public Class<?> bridge(String name) throws ClassNotFoundException {
        return loadClass(BRIDGE + name);
    }

    private static final class Parent extends ClassLoader {
        private final ClassLoader module;

        Parent(ClassLoader plugin, ClassLoader module) {
            super(plugin);
            this.module = module;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith(BRIDGE)) throw new ClassNotFoundException(name);
            if (name.startsWith(API)) return module.loadClass(name);
            return super.loadClass(name, resolve);
        }
    }
}
