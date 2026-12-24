package com.eggfine.hypergo.hook.core

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Process
import com.eggfine.hypergo.BuildConfig
import dalvik.system.BaseDexClassLoader
import io.github.libxposed.api.XposedModule
import org.json.JSONArray
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.Method
import java.nio.charset.StandardCharsets
import java.util.ArrayDeque
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Serializable descriptor for a resolved Java/DEX method signature.
 * Supports resolving primitive types, Java source-style arrays (`byte[]`, `java.lang.String[]`),
 * JVM binary arrays (`[B`, `[Ljava.lang.String;`), JVM descriptors (`Ljava/lang/String;`),
 * and standard binary class names against a target host `ClassLoader`.
 */
data class DexMethodDescriptor(
    val className: String,
    val methodName: String,
    val paramTypeNames: List<String> = emptyList()
) {
    fun resolve(classLoader: ClassLoader): Method? {
        if (className.isBlank() || methodName.isBlank()) return null
        val targetClass = resolveType(className, classLoader) ?: return null
        val paramClasses = Array<Class<*>>(paramTypeNames.size) { index ->
            resolveType(paramTypeNames[index], classLoader) ?: return null
        }

        var current: Class<*>? = targetClass
        while (current != null) {
            try {
                val method = current.getDeclaredMethod(methodName, *paramClasses)
                method.isAccessible = true
                return method
            } catch (_: NoSuchMethodException) {
                current = current.superclass
            } catch (_: Throwable) {
                return null
            }
        }

        return runCatching {
            targetClass.getMethod(methodName, *paramClasses).apply {
                isAccessible = true
            }
        }.getOrNull()
    }

    companion object {
        private fun resolveType(rawName: String, classLoader: ClassLoader): Class<*>? {
            val trimmed = rawName.trim()
            if (trimmed.isEmpty()) return null

            // 1. Primitives and single-char JVM primitive descriptors
            resolvePrimitive(trimmed)?.let { return it }

            // 2. Source-style array suffixes, e.g. "byte[]", "java.lang.String[][]"
            if (trimmed.endsWith("[]")) {
                var dimensions = 0
                var base = trimmed
                while (base.endsWith("[]")) {
                    dimensions++
                    base = base.removeSuffix("[]").trim()
                }
                var component = resolveType(base, classLoader) ?: return null
                repeat(dimensions) {
                    component = ReflectArray.newInstance(component, 0).javaClass
                }
                return component
            }

            // 3. JVM binary array names, e.g. "[B", "[[I", "[Ljava.lang.String;", "[Ljava/lang/String;"
            if (trimmed.startsWith("[")) {
                val normalized = trimmed.replace('/', '.')
                return runCatching { Class.forName(normalized, false, classLoader) }.getOrNull()
            }

            // 4. JVM object descriptors, e.g. "Ljava/lang/String;"
            if (trimmed.startsWith("L") && trimmed.endsWith(";") && trimmed.length > 2) {
                val inner = trimmed.substring(1, trimmed.length - 1).replace('/', '.')
                return runCatching { Class.forName(inner, false, classLoader) }.getOrNull()
            }

            // 5. Standard binary class name
            val normalizedClass = trimmed.replace('/', '.')
            return runCatching { Class.forName(normalizedClass, false, classLoader) }.getOrNull()
        }

        private fun resolvePrimitive(name: String): Class<*>? = when (name) {
            "boolean", "Z" -> Boolean::class.javaPrimitiveType
            "byte", "B" -> Byte::class.javaPrimitiveType
            "char", "C" -> Char::class.javaPrimitiveType
            "short", "S" -> Short::class.javaPrimitiveType
            "int", "I" -> Int::class.javaPrimitiveType
            "long", "J" -> Long::class.javaPrimitiveType
            "float", "F" -> Float::class.javaPrimitiveType
            "double", "D" -> Double::class.javaPrimitiveType
            "void", "V" -> Void.TYPE
            else -> null
        }
    }
}

/**
 * Cross-process persistent DexKit obfuscation cache with lazy native loading and zero-residue teardown.
 *
 * Performance & safety guarantees:
 * - Cold-start cache hit path reads only the host-private `.properties` file and NEVER loads
 *   `libdexkit.so` or creates a `DexKitBridge` (<1 ms overhead, 0 native memory).
 * - Cache header validates `apk_size`, `apk_mtime`, `cache_epoch`, `schema_version` and the installed
 *   module; host or module updates and manual epoch increments automatically trigger a clean re-scan and
 *   atomic overwrite.
 * - `DexKitBridge` is created lazily on the first cache miss and closed unconditionally in
 *   `endPackage()` so native memory is immediately reclaimed after strategy installation.
 * - Native library loading resolves `libdexkit.so` from `module.moduleApplicationInfo` (extracted
 *   `nativeLibraryDir` or uncompressed `sourceDir!/lib/<abi>/libdexkit.so`) with fallback to module
 *   `ClassLoader.findLibrary("dexkit")` and `System.loadLibrary("dexkit")`; failures degrade silently.
 */
object DexKitCacheManager {
    private const val SCHEMA_VERSION = 1
    private const val CACHE_FILE_NAME = "hypergo_dexkit_cache.properties"
    private const val MAX_CACHE_FILE_BYTES = 4L * 1024L * 1024L
    private const val STALE_TMP_AGE_MS = 5L * 60L * 1000L
    private const val DEXKIT_LIB_NAME = "dexkit"
    private const val DEXKIT_LIB_FILE = "libdexkit.so"

    private const val META_SCHEMA_VERSION = "__meta.schema_version"
    private const val META_PACKAGE_NAME = "__meta.package_name"
    private const val META_APK_PATH = "__meta.apk_path"
    private const val META_APK_SIZE = "__meta.apk_size"
    private const val META_APK_MTIME = "__meta.apk_mtime"
    private const val META_CACHE_EPOCH = "__meta.cache_epoch"
    private const val META_MODULE = "__meta.module"

    private const val KEY_PREFIX_CLASS = "c."
    private const val KEY_PREFIX_METHOD = "m."
    private const val KEY_PREFIX_STRINGS = "s."
    private const val MISS_SENTINEL = "__MISS__"
    private const val EMPTY_LIST_SENTINEL = "__EMPTY__"

    private data class CacheFingerprint(
        val packageName: String,
        val apkPath: String,
        val apkSize: Long,
        val apkMtime: Long,
        val cacheEpoch: Int,
        /** Changes with every install, as a new version may search in another way. */
        val module: String,
        val schemaVersion: Int = SCHEMA_VERSION
    )

    private class PackageCacheState(
        val fingerprint: CacheFingerprint,
        val entries: ConcurrentHashMap<String, String> = ConcurrentHashMap(),
        val fileLock: Any = Any()
    )

    private class PackageSession(
        val module: XposedModule,
        val packageName: String,
        val apkPath: String?,
        val classLoader: ClassLoader,
        val cacheEnabled: Boolean,
        val cacheEpoch: Int
    ) {
        val startNanos: Long = System.nanoTime()
        var cacheState: PackageCacheState? = null
        var cacheInitialized: Boolean = false
        var dirty: Boolean = false
        var bridge: DexKitBridge? = null
        var bridgeOpenAttempted: Boolean = false
        var sessionHits: Int = 0
        var sessionMisses: Int = 0
        var sessionScans: Int = 0
    }

    private val sessionStack = ThreadLocal<ArrayDeque<PackageSession>>()
    private val packageCaches = ConcurrentHashMap<String, PackageCacheState>()
    private val tmpFileSeq = AtomicLong(0L)

    private val nativeLoadLock = Any()

    @Volatile
    private var nativeLoaded: Boolean = false

    @Volatile
    private var nativeLoadFailed: Boolean = false

    @Volatile
    private var nativeLoadSource: String = "unloaded"

    private val totalCacheHits = AtomicLong(0L)
    private val totalNegativeHits = AtomicLong(0L)
    private val totalCacheMisses = AtomicLong(0L)
    private val totalLiveScans = AtomicLong(0L)
    private val totalBridgeOpens = AtomicLong(0L)
    private val totalDiskWrites = AtomicLong(0L)
    private val totalDiskInvalidations = AtomicLong(0L)
    private val totalScanNanos = AtomicLong(0L)
    private val lastDiskLoadMicros = AtomicLong(0L)

    @Volatile
    private var lastSessionPackage: String = "none"

    @Volatile
    private var lastSessionEpoch: Int = 0

    @Volatile
    private var lastSessionApkSize: Long = -1L

    fun beginPackage(
        module: XposedModule,
        packageName: String,
        apkPath: String?,
        classLoader: ClassLoader,
        cacheEnabled: Boolean,
        cacheEpoch: Int
    ) {
        val stack = sessionStack.get() ?: ArrayDeque<PackageSession>().also { sessionStack.set(it) }
        stack.push(
            PackageSession(
                module = module,
                packageName = packageName,
                apkPath = apkPath?.takeIf { it.isNotBlank() },
                classLoader = classLoader,
                cacheEnabled = cacheEnabled,
                cacheEpoch = cacheEpoch
            )
        )
    }

    fun endPackage() {
        val stack = sessionStack.get() ?: return
        val session = if (stack.isEmpty()) null else stack.pop()
        if (stack.isEmpty()) {
            sessionStack.remove()
        }
        if (session == null) return

        val openedBridge = session.bridge != null
        val bridgeToClose = session.bridge
        session.bridge = null
        if (bridgeToClose != null) {
            runCatching { bridgeToClose.close() }.onFailure { t ->
                HookLogger.codedWarn(
                    module = session.module,
                    code = "LSM-DEXKIT-005",
                    event = "dexkit_bridge_close_failed",
                    target = session.packageName,
                    reason = t.javaClass.simpleName,
                    recover = "ignore"
                )
            }
        }

        val state = session.cacheState
        var flushedToDisk = false
        if (session.cacheEnabled && session.dirty && state != null) {
            flushedToDisk = runCatching {
                flushDiskCache(session.module, session.packageName, state)
            }.getOrDefault(false)
        }

        val elapsedNanos = (System.nanoTime() - session.startNanos).coerceAtLeast(0L)
        if (openedBridge) {
            totalScanNanos.addAndGet(elapsedNanos)
        }

        if (openedBridge || flushedToDisk) {
            val elapsedMs = elapsedNanos / 1_000_000L
            HookLogger.info(
                session.module,
                "dexkit_session_closed",
                "package=${session.packageName} hits=${session.sessionHits} misses=${session.sessionMisses} " +
                    "scans=${session.sessionScans} bridgeOpened=$openedBridge diskFlushed=$flushedToDisk " +
                    "epoch=${session.cacheEpoch} elapsedMs=$elapsedMs"
            )
        }
    }

    fun getOrFindClass(
        cacheKey: String,
        finder: (DexKitBridge) -> String?
    ): String? {
        val normalizedKey = cacheKey.trim()
        if (normalizedKey.isEmpty()) return null
        val session = currentSession() ?: return null
        val state = ensureSessionCache(session)
        val storageKey = KEY_PREFIX_CLASS + normalizedKey

        state.entries[storageKey]?.let { cached ->
            session.sessionHits++
            if (cached == MISS_SENTINEL) {
                totalNegativeHits.incrementAndGet()
                return null
            }
            totalCacheHits.incrementAndGet()
            return cached
        }

        session.sessionMisses++
        totalCacheMisses.incrementAndGet()
        val bridge = getOrOpenBridge(session) ?: return null

        val found = try {
            finder(bridge)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (t: Throwable) {
            HookLogger.codedWarn(
                module = session.module,
                code = "LSM-DEXKIT-003",
                event = "dexkit_find_class_failed",
                target = "${session.packageName}:$normalizedKey",
                reason = t.javaClass.simpleName + ":" + (t.message ?: ""),
                recover = "skip_cache"
            )
            return null
        }

        session.sessionScans++
        totalLiveScans.incrementAndGet()
        state.entries[storageKey] = found ?: MISS_SENTINEL
        session.dirty = true
        return found
    }

    fun getOrFindMethod(
        cacheKey: String,
        finder: (DexKitBridge) -> DexMethodDescriptor?
    ): DexMethodDescriptor? {
        val normalizedKey = cacheKey.trim()
        if (normalizedKey.isEmpty()) return null
        val session = currentSession() ?: return null
        val state = ensureSessionCache(session)
        val storageKey = KEY_PREFIX_METHOD + normalizedKey

        state.entries[storageKey]?.let { cached ->
            if (cached == MISS_SENTINEL) {
                session.sessionHits++
                totalNegativeHits.incrementAndGet()
                return null
            }
            val parsed = decodeMethodDescriptor(cached)
            if (parsed != null) {
                session.sessionHits++
                totalCacheHits.incrementAndGet()
                return parsed
            }
            // Corrupted entry: drop it and fall through to live scan
            state.entries.remove(storageKey)
        }

        session.sessionMisses++
        totalCacheMisses.incrementAndGet()
        val bridge = getOrOpenBridge(session) ?: return null

        val found = try {
            finder(bridge)?.takeIf { it.className.isNotBlank() && it.methodName.isNotBlank() }
        } catch (t: Throwable) {
            HookLogger.codedWarn(
                module = session.module,
                code = "LSM-DEXKIT-003",
                event = "dexkit_find_method_failed",
                target = "${session.packageName}:$normalizedKey",
                reason = t.javaClass.simpleName + ":" + (t.message ?: ""),
                recover = "skip_cache"
            )
            return null
        }

        session.sessionScans++
        totalLiveScans.incrementAndGet()
        state.entries[storageKey] = if (found != null) encodeMethodDescriptor(found) else MISS_SENTINEL
        session.dirty = true
        return found
    }

    fun getOrFindStrings(
        cacheKey: String,
        finder: (DexKitBridge) -> List<String>
    ): List<String> {
        val normalizedKey = cacheKey.trim()
        if (normalizedKey.isEmpty()) return emptyList()
        val session = currentSession() ?: return emptyList()
        val state = ensureSessionCache(session)
        val storageKey = KEY_PREFIX_STRINGS + normalizedKey

        state.entries[storageKey]?.let { cached ->
            if (cached == MISS_SENTINEL || cached == EMPTY_LIST_SENTINEL) {
                session.sessionHits++
                totalNegativeHits.incrementAndGet()
                return emptyList()
            }
            val parsed = decodeStringList(cached)
            if (parsed != null) {
                session.sessionHits++
                totalCacheHits.incrementAndGet()
                return parsed
            }
            state.entries.remove(storageKey)
        }

        session.sessionMisses++
        totalCacheMisses.incrementAndGet()
        val bridge = getOrOpenBridge(session) ?: return emptyList()

        val found = try {
            finder(bridge)
        } catch (t: Throwable) {
            HookLogger.codedWarn(
                module = session.module,
                code = "LSM-DEXKIT-003",
                event = "dexkit_find_strings_failed",
                target = "${session.packageName}:$normalizedKey",
                reason = t.javaClass.simpleName + ":" + (t.message ?: ""),
                recover = "skip_cache"
            )
            return emptyList()
        }

        session.sessionScans++
        totalLiveScans.incrementAndGet()
        state.entries[storageKey] = if (found.isEmpty()) EMPTY_LIST_SENTINEL else encodeStringList(found)
        session.dirty = true
        return found
    }

    fun clearInMemoryCache() {
        packageCaches.clear()
        synchronized(nativeLoadLock) {
            if (!nativeLoaded) {
                nativeLoadFailed = false
                nativeLoadSource = "unloaded"
            }
        }
        totalCacheHits.set(0L)
        totalNegativeHits.set(0L)
        totalCacheMisses.set(0L)
        totalLiveScans.set(0L)
        totalBridgeOpens.set(0L)
        totalDiskWrites.set(0L)
        totalDiskInvalidations.set(0L)
        totalScanNanos.set(0L)
        lastDiskLoadMicros.set(0L)
        lastSessionPackage = "none"
        lastSessionEpoch = 0
        lastSessionApkSize = -1L
    }

    fun getRuntimeStats(): String {
        return "schema=v$SCHEMA_VERSION, nativeLoaded=$nativeLoaded($nativeLoadSource), " +
            "packages=${packageCaches.size}, hits=${totalCacheHits.get()}, " +
            "negHits=${totalNegativeHits.get()}, misses=${totalCacheMisses.get()}, " +
            "scans=${totalLiveScans.get()}, bridgeOpens=${totalBridgeOpens.get()}, " +
            "scanMs=${totalScanNanos.get() / 1_000_000L}, diskLoadUs=${lastDiskLoadMicros.get()}, " +
            "diskWrites=${totalDiskWrites.get()}, invalidations=${totalDiskInvalidations.get()}, " +
            "lastPkg=$lastSessionPackage(epoch=$lastSessionEpoch, apkBytes=$lastSessionApkSize)"
    }

    private fun currentSession(): PackageSession? {
        val stack = sessionStack.get() ?: return null
        return if (stack.isEmpty()) null else stack.peek()
    }

    private fun ensureSessionCache(session: PackageSession): PackageCacheState {
        if (session.cacheInitialized) {
            session.cacheState?.let { return it }
        }
        session.cacheInitialized = true

        val fingerprint = buildFingerprint(session.module, session.packageName, session.apkPath, session.cacheEpoch)
        lastSessionPackage = fingerprint.packageName
        lastSessionEpoch = fingerprint.cacheEpoch
        lastSessionApkSize = fingerprint.apkSize
        if (!session.cacheEnabled) {
            val ephemeral = PackageCacheState(fingerprint = fingerprint)
            session.cacheState = ephemeral
            return ephemeral
        }

        val existing = packageCaches[session.packageName]
        if (existing != null && existing.fingerprint == fingerprint) {
            session.cacheState = existing
            return existing
        }

        val freshState = PackageCacheState(fingerprint = fingerprint)
        loadDiskCacheInto(session.module, session.packageName, freshState)
        packageCaches[session.packageName] = freshState
        session.cacheState = freshState
        return freshState
    }

    private fun buildFingerprint(
        module: XposedModule,
        packageName: String,
        apkPath: String?,
        cacheEpoch: Int
    ): CacheFingerprint {
        val safePath = apkPath ?: ""
        var size = -1L
        var mtime = -1L
        if (safePath.isNotEmpty()) {
            runCatching {
                val apkFile = File(safePath)
                if (apkFile.isFile) {
                    size = apkFile.length()
                    mtime = apkFile.lastModified()
                }
            }
        }
        return CacheFingerprint(
            packageName = packageName,
            apkPath = safePath,
            apkSize = size,
            apkMtime = mtime,
            cacheEpoch = cacheEpoch,
            module = "${BuildConfig.VERSION_CODE} ${runCatching { module.moduleApplicationInfo.sourceDir }.getOrNull()}",
            schemaVersion = SCHEMA_VERSION
        )
    }

    private fun loadDiskCacheInto(
        module: XposedModule,
        packageName: String,
        state: PackageCacheState
    ) {
        val cacheFile = resolveCacheFile(packageName, createParent = false) ?: return
        if (!cacheFile.isFile || !cacheFile.canRead()) return

        synchronized(state.fileLock) {
            val startNanos = System.nanoTime()
            runCatching {
                val fileSize = cacheFile.length()
                if (fileSize <= 0L || fileSize > MAX_CACHE_FILE_BYTES) {
                    totalDiskInvalidations.incrementAndGet()
                    runCatching { cacheFile.delete() }
                    return
                }

                val props = Properties()
                FileInputStream(cacheFile).use { fis ->
                    InputStreamReader(fis, StandardCharsets.UTF_8).use { reader ->
                        props.load(reader)
                    }
                }

                if (!matchesFingerprint(props, state.fingerprint)) {
                    totalDiskInvalidations.incrementAndGet()
                    runCatching { cacheFile.delete() }
                    return
                }

                for (keyObj in props.stringPropertyNames()) {
                    if (isCacheEntryKey(keyObj)) {
                        props.getProperty(keyObj)?.let { value ->
                            state.entries[keyObj] = value
                        }
                    }
                }
                lastDiskLoadMicros.set(((System.nanoTime() - startNanos) / 1_000L).coerceAtLeast(0L))
            }.onFailure { t ->
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-DEXKIT-004",
                    event = "dexkit_cache_read_failed",
                    target = cacheFile.absolutePath,
                    reason = t.javaClass.simpleName,
                    recover = "rescan"
                )
            }
        }
    }

    private fun flushDiskCache(
        module: XposedModule,
        packageName: String,
        state: PackageCacheState
    ): Boolean {
        val cacheFile = resolveCacheFile(packageName, createParent = true) ?: return false
        val parentDir = cacheFile.parentFile ?: return false

        return synchronized(state.fileLock) {
            cleanupStaleTempFiles(parentDir)
            val tmpFile = File(
                parentDir,
                "$CACHE_FILE_NAME.${Process.myPid()}.${tmpFileSeq.incrementAndGet()}.tmp"
            )
            try {
                val props = Properties()
                val fp = state.fingerprint

                // Preserve keys written concurrently by sibling processes of the same package
                // when their on-disk fingerprint matches the current APK & epoch.
                if (cacheFile.isFile && cacheFile.canRead()) {
                    runCatching {
                        val existingProps = Properties()
                        FileInputStream(cacheFile).use { fis ->
                            InputStreamReader(fis, StandardCharsets.UTF_8).use { reader ->
                                existingProps.load(reader)
                            }
                        }
                        if (matchesFingerprint(existingProps, fp)) {
                            for (keyObj in existingProps.stringPropertyNames()) {
                                if (isCacheEntryKey(keyObj)) {
                                    existingProps.getProperty(keyObj)?.let { value ->
                                        props.setProperty(keyObj, value)
                                    }
                                }
                            }
                        }
                    }
                }

                props.setProperty(META_SCHEMA_VERSION, fp.schemaVersion.toString())
                props.setProperty(META_PACKAGE_NAME, fp.packageName)
                props.setProperty(META_APK_PATH, fp.apkPath)
                props.setProperty(META_APK_SIZE, fp.apkSize.toString())
                props.setProperty(META_APK_MTIME, fp.apkMtime.toString())
                props.setProperty(META_CACHE_EPOCH, fp.cacheEpoch.toString())
                props.setProperty(META_MODULE, fp.module)

                for ((k, v) in state.entries) {
                    props.setProperty(k, v)
                }

                FileOutputStream(tmpFile).use { fos ->
                    OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                        props.store(writer, "HyperGO DexKit persistent cache")
                        writer.flush()
                    }
                    runCatching { fos.fd.sync() }
                }

                var renamed = tmpFile.renameTo(cacheFile)
                if (!renamed) {
                    if (cacheFile.exists()) {
                        cacheFile.delete()
                    }
                    renamed = tmpFile.renameTo(cacheFile)
                }
                if (renamed) {
                    totalDiskWrites.incrementAndGet()
                    true
                } else {
                    HookLogger.codedWarn(
                        module = module,
                        code = "LSM-DEXKIT-004",
                        event = "dexkit_cache_rename_failed",
                        target = cacheFile.absolutePath,
                        reason = "renameTo_false",
                        recover = "in_memory_only"
                    )
                    false
                }
            } catch (t: Throwable) {
                HookLogger.codedWarn(
                    module = module,
                    code = "LSM-DEXKIT-004",
                    event = "dexkit_cache_write_failed",
                    target = cacheFile.absolutePath,
                    reason = t.javaClass.simpleName,
                    recover = "in_memory_only"
                )
                false
            } finally {
                if (tmpFile.exists()) {
                    runCatching { tmpFile.delete() }
                }
            }
        }
    }

    private fun resolveCacheFile(packageName: String, createParent: Boolean): File? {
        if (packageName.isBlank() ||
            packageName == "system" ||
            packageName == "android" ||
            packageName.contains('/') ||
            packageName.contains('\\') ||
            packageName.contains("..")
        ) {
            return null
        }

        val userId = (Process.myUid() / 100_000).coerceAtLeast(0)
        val candidates = ArrayList<File>(5)

        // 1. Primary host private CE cache directory: /data/user/<userId>/<pkg>/cache
        candidates.add(File("/data/user/$userId/$packageName/cache"))

        // 2. Host Application.cacheDir / codeCacheDir when ActivityThread is already bound
        currentApplicationOrNull()?.let { app ->
            if (app.packageName == packageName) {
                runCatching { app.cacheDir }.getOrNull()?.let { candidates.add(it) }
                runCatching { app.codeCacheDir }.getOrNull()?.let { candidates.add(it) }
            }
        }

        // 3. Fallback code_cache and Direct-Boot DE cache directory
        candidates.add(File("/data/user/$userId/$packageName/code_cache"))
        candidates.add(File("/data/user_de/$userId/$packageName/cache"))

        for (dir in candidates) {
            if (dir.isDirectory && dir.canWrite()) {
                return File(dir, CACHE_FILE_NAME)
            }
            if (createParent && !dir.exists() && dir.parentFile?.isDirectory == true) {
                runCatching { dir.mkdirs() }
                if (dir.isDirectory && dir.canWrite()) {
                    return File(dir, CACHE_FILE_NAME)
                }
            }
        }
        return null
    }

    @SuppressLint("PrivateApi")
    private fun currentApplicationOrNull(): Context? = runCatching {
        val activityThreadClass = Class.forName("android.app.ActivityThread")
        val method = activityThreadClass.getDeclaredMethod("currentApplication")
        method.isAccessible = true
        method.invoke(null) as? Context
    }.getOrNull()

    private fun getOrOpenBridge(session: PackageSession): DexKitBridge? {
        session.bridge?.let { return it }
        if (session.bridgeOpenAttempted) return null
        session.bridgeOpenAttempted = true

        if (!ensureNativeLoaded(session.module)) {
            return null
        }

        val apkPath = session.apkPath
        val bridge = runCatching {
            if (!apkPath.isNullOrBlank() && File(apkPath).isFile) {
                DexKitBridge.create(apkPath)
            } else {
                DexKitBridge.create(session.classLoader, true)
            }
        }.recoverCatching { firstError ->
            if (!apkPath.isNullOrBlank()) {
                DexKitBridge.create(session.classLoader, true)
            } else {
                throw firstError
            }
        }.onFailure { t ->
            HookLogger.codedWarn(
                module = session.module,
                code = "LSM-DEXKIT-002",
                event = "dexkit_bridge_create_failed",
                target = "${session.packageName}(${apkPath ?: "classLoader"})",
                reason = t.javaClass.simpleName + ":" + (t.message ?: ""),
                recover = "fallback_reflection"
            )
        }.getOrNull() ?: return null

        runCatching {
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
            bridge.setThreadNum(threads)
        }
        session.bridge = bridge
        totalBridgeOpens.incrementAndGet()
        return bridge
    }

    private fun ensureNativeLoaded(module: XposedModule): Boolean {
        if (nativeLoaded) return true
        synchronized(nativeLoadLock) {
            if (nativeLoaded) return true
            if (nativeLoadFailed) return false

            val errors = ArrayList<String>(6)

            // 1. Official libxposed API 102: XposedInterface.getModuleApplicationInfo()
            val moduleAppInfo = runCatching { module.moduleApplicationInfo }
                .onFailure { errors.add("moduleAppInfo:${it.javaClass.simpleName}") }
                .getOrNull()

            // 1a. Extracted nativeLibraryDir/libdexkit.so
            val nativeLibDir = moduleAppInfo?.nativeLibraryDir
            if (!nativeLibDir.isNullOrBlank()) {
                val extracted = File(nativeLibDir, DEXKIT_LIB_FILE)
                if (extracted.isFile && extracted.canRead()) {
                    if (trySystemLoad(extracted.absolutePath, "nativeLibraryDir", errors)) {
                        return true
                    }
                }
            }

            // 1b. Direct dlopen from uncompressed module APK zip entry: <apk>!/lib/<abi>/libdexkit.so
            val apkCandidates = ArrayList<String>(4)
            moduleAppInfo?.sourceDir?.takeIf { it.isNotBlank() }?.let { apkCandidates.add(it) }
            moduleAppInfo?.splitSourceDirs?.forEach { split ->
                if (!split.isNullOrBlank()) apkCandidates.add(split)
            }
            val abis = preferredAbis()
            for (apk in apkCandidates) {
                if (!File(apk).isFile) continue
                for (abi in abis) {
                    val zipLibPath = "$apk!/lib/$abi/$DEXKIT_LIB_FILE"
                    if (trySystemLoad(zipLibPath, "moduleApk:$abi", errors)) {
                        return true
                    }
                }
            }

            // 2. Fallback: module ClassLoader.findLibrary("dexkit") (PathClassLoader / LspModuleClassLoader)
            val clLibPath = findLibraryFromClassLoader(DexKitCacheManager::class.java.classLoader)
            if (!clLibPath.isNullOrBlank()) {
                if (trySystemLoad(clLibPath, "classLoader.findLibrary", errors)) {
                    return true
                }
            }

            // 3. Final fallback: System.loadLibrary("dexkit")
            val loadedByName = runCatching {
                System.loadLibrary(DEXKIT_LIB_NAME)
                true
            }.onFailure { t ->
                errors.add("loadLibrary:${t.javaClass.simpleName}:${t.message}")
            }.getOrDefault(false)
            if (loadedByName) {
                nativeLoaded = true
                nativeLoadSource = "System.loadLibrary"
                return true
            }

            nativeLoadFailed = true
            nativeLoadSource = "failed"
            HookLogger.codedWarn(
                module = module,
                code = "LSM-DEXKIT-001",
                event = "dexkit_native_load_failed",
                target = DEXKIT_LIB_FILE,
                reason = errors.joinToString(";").take(240),
                recover = "fallback_reflection"
            )
            return false
        }
    }

    @SuppressLint("UnsafeDynamicallyLoadedCode")
    private fun trySystemLoad(path: String, sourceLabel: String, errors: MutableList<String>): Boolean {
        return runCatching {
            System.load(path)
            nativeLoaded = true
            nativeLoadSource = sourceLabel
            true
        }.onFailure { t ->
            errors.add("$sourceLabel:${t.javaClass.simpleName}:${t.message}")
        }.getOrDefault(false)
    }

    private fun preferredAbis(): Array<String> {
        val bitMatched = if (Process.is64Bit()) {
            Build.SUPPORTED_64_BIT_ABIS
        } else {
            Build.SUPPORTED_32_BIT_ABIS
        }
        return if (bitMatched.isNotEmpty()) bitMatched else Build.SUPPORTED_ABIS
    }

    private fun findLibraryFromClassLoader(classLoader: ClassLoader?): String? {
        if (classLoader == null) return null
        if (classLoader is BaseDexClassLoader) {
            val found = runCatching { classLoader.findLibrary(DEXKIT_LIB_NAME) }.getOrNull()
            if (!found.isNullOrBlank()) return found
        }
        return runCatching {
            var current: Class<*>? = classLoader.javaClass
            while (current != null) {
                try {
                    val method = current.getDeclaredMethod("findLibrary", String::class.java)
                    method.isAccessible = true
                    val path = method.invoke(classLoader, DEXKIT_LIB_NAME) as? String
                    if (!path.isNullOrBlank()) return@runCatching path
                } catch (_: NoSuchMethodException) {
                }
                current = current.superclass
            }
            null
        }.getOrNull()
    }

    private fun matchesFingerprint(props: Properties, fp: CacheFingerprint): Boolean {
        val storedApkPath = props.getProperty(META_APK_PATH).orEmpty()
        val apkPathMatches = fp.apkPath.isEmpty() || storedApkPath.isEmpty() || storedApkPath == fp.apkPath
        return apkPathMatches &&
            props.getProperty(META_SCHEMA_VERSION) == fp.schemaVersion.toString() &&
            props.getProperty(META_PACKAGE_NAME) == fp.packageName &&
            props.getProperty(META_CACHE_EPOCH) == fp.cacheEpoch.toString() &&
            props.getProperty(META_MODULE) == fp.module &&
            props.getProperty(META_APK_SIZE) == fp.apkSize.toString() &&
            props.getProperty(META_APK_MTIME) == fp.apkMtime.toString()
    }

    private fun cleanupStaleTempFiles(parentDir: File) {
        val cutoff = System.currentTimeMillis() - STALE_TMP_AGE_MS
        runCatching {
            parentDir.listFiles()?.forEach { candidate ->
                val name = candidate.name
                if (name.startsWith("$CACHE_FILE_NAME.") &&
                    name.endsWith(".tmp") &&
                    candidate.isFile &&
                    candidate.lastModified() in 1L..cutoff
                ) {
                    candidate.delete()
                }
            }
        }
    }

    private fun isCacheEntryKey(key: String): Boolean {
        return key.startsWith(KEY_PREFIX_CLASS) ||
            key.startsWith(KEY_PREFIX_METHOD) ||
            key.startsWith(KEY_PREFIX_STRINGS)
    }

    private fun encodeMethodDescriptor(descriptor: DexMethodDescriptor): String {
        val params = descriptor.paramTypeNames.joinToString(",") { it.trim() }
        return "${descriptor.className.trim()}|${descriptor.methodName.trim()}|$params"
    }

    private fun decodeMethodDescriptor(raw: String): DexMethodDescriptor? {
        val parts = raw.split("|", limit = 3)
        if (parts.size < 2) return null
        val cls = parts[0].trim()
        val method = parts[1].trim()
        if (cls.isEmpty() || method.isEmpty()) return null
        val params = if (parts.size == 3 && parts[2].isNotBlank()) {
            parts[2].split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        return DexMethodDescriptor(
            className = cls,
            methodName = method,
            paramTypeNames = params
        )
    }

    private fun encodeStringList(values: List<String>): String {
        val json = JSONArray()
        for (item in values) {
            json.put(item)
        }
        return json.toString()
    }

    private fun decodeStringList(raw: String): List<String>? = runCatching {
        val json = JSONArray(raw)
        List(json.length()) { index -> json.getString(index) }
    }.getOrNull()
}
