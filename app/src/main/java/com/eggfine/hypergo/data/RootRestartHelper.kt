package com.eggfine.hypergo.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val KILL_SYSTEM_UI_CMD =
    "pid=\$(pidof com.android.systemui); if [ -n \"\$pid\" ]; then kill -9 \$pid; else killall com.android.systemui 2>/dev/null || pkill -f com.android.systemui; fi"

enum class RestartTarget(
    @StringRes val labelRes: Int,
    val command: String,
    val needsConfirm: Boolean = false
) {
    SYSTEM_UI(
        labelRes = R.string.restart_system_ui,
        command = KILL_SYSTEM_UI_CMD
    ),
    APP_INSTALL_STORE(
        labelRes = R.string.restart_installer_app_store_and_updater,
        command = "am force-stop com.miui.packageinstaller; am force-stop com.xiaomi.market; am force-stop com.android.updater"
    ),
    SECURITY_SERVICES(
        labelRes = R.string.restart_security_and_related_services,
        command = "am force-stop com.miui.securitycenter; am force-stop com.miui.guardprovider; am force-stop com.xiaomi.joyose; am force-stop com.xiaomi.trustservice; am force-stop com.miui.analytics; am force-stop com.miui.powerkeeper"
    ),
    SETTINGS_STORAGE(
        labelRes = R.string.restart_settings_and_file_manager,
        command = "am force-stop com.android.settings; am force-stop com.android.externalstorage; am force-stop com.android.fileexplorer; am force-stop com.android.photopicker"
    ),
    ALL_SCOPES(
        labelRes = R.string.restart_all_active_scopes,
        command = KILL_SYSTEM_UI_CMD
    ),
    SOFT_REBOOT(
        labelRes = R.string.soft_reboot_zygote,
        command = "setprop ctl.restart zygote",
        needsConfirm = true
    ),
    REBOOT(
        labelRes = R.string.reboot_phone,
        command = "svc power reboot || reboot",
        needsConfirm = true
    )
}

data class InstalledRootManager(
    val packageName: String,
    val displayName: String
)

data class RestartResult(
    val success: Boolean,
    val message: String,
    val isRootDenied: Boolean = false
)

object RootRestartHelper {

    private val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")

    private data class RootManagerCandidate(
        val packageName: String,
        val displayName: String,
        val launcherActivities: List<String>
    )

    private val ROOT_MANAGER_CANDIDATES = listOf(
        RootManagerCandidate(
            packageName = "com.sukisu.ultra",
            displayName = "SukiSU Ultra",
            launcherActivities = listOf(
                "com.sukisu.ultra.ui.MainActivity",
                "me.weishu.kernelsu.ui.MainActivity"
            )
        ),
        RootManagerCandidate(
            packageName = "com.rifsxd.ksunext",
            displayName = "KernelSU Next",
            launcherActivities = listOf(
                "com.rifsxd.ksunext.ui.MainActivity",
                "me.weishu.kernelsu.ui.MainActivity"
            )
        ),
        RootManagerCandidate(
            packageName = "me.weishu.kernelsu",
            displayName = "KernelSU",
            launcherActivities = listOf("me.weishu.kernelsu.ui.MainActivity")
        ),
        RootManagerCandidate(
            packageName = "me.bmax.apatch",
            displayName = "APatch",
            launcherActivities = listOf("me.bmax.apatch.ui.MainActivity")
        ),
        RootManagerCandidate(
            packageName = "com.topjohnwu.magisk",
            displayName = "Magisk",
            launcherActivities = listOf("com.topjohnwu.magisk.ui.MainActivity")
        ),
        RootManagerCandidate(
            packageName = "io.github.vvb2060.magisk",
            displayName = "Magisk Alpha",
            launcherActivities = listOf(
                "com.topjohnwu.magisk.ui.MainActivity",
                "io.github.vvb2060.magisk.ui.MainActivity"
            )
        )
    )

    /**
     * Detects the highest-priority installed Root Manager (SukiSU Ultra -> KernelSU Next ->
     * KernelSU -> APatch -> Magisk -> Magisk Alpha).
     */
    fun detectInstalledRootManager(context: Context): InstalledRootManager? {
        val pm = context.packageManager
        for (candidate in ROOT_MANAGER_CANDIDATES) {
            if (isPackageVisible(pm, candidate)) {
                return InstalledRootManager(candidate.packageName, candidate.displayName)
            }
        }
        return null
    }

    /**
     * Opens the installed Root Manager app so the user can grant Superuser permission to HyperGO.
     * Falls back to explicit exported launcher ComponentNames so launching succeeds on Android 17
     * even when PackageManager visibility filtering hides package queries.
     */
    fun openRootManager(context: Context): Boolean {
        val pm = context.packageManager
        val detected = detectInstalledRootManager(context)
        if (detected != null) {
            val cand = ROOT_MANAGER_CANDIDATES.firstOrNull { it.packageName == detected.packageName }
            if (tryLaunchCandidate(context, pm, detected.packageName, cand?.launcherActivities.orEmpty())) {
                return true
            }
        }
        for (candidate in ROOT_MANAGER_CANDIDATES) {
            if (tryLaunchCandidate(context, pm, candidate.packageName, candidate.launcherActivities)) {
                return true
            }
        }
        return false
    }

    /**
     * Fast non-hanging check (`<= 1.5s`) verifying whether HyperGO currently has `uid=0` su access.
     */
    fun checkRootGrantedQuick(): Boolean {
        val probeBins = listOf(
            "su",
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su"
        )
        val deadlineNs = System.nanoTime() + 1_500_000_000L
        for (suBin in probeBins) {
            val remainingMs = ((deadlineNs - System.nanoTime()) / 1_000_000L)
            if (remainingMs <= 80L) break
            val proc = try {
                ProcessBuilder(suBin, "-c", "id")
                    .redirectErrorStream(true)
                    .start()
            } catch (_: Throwable) {
                continue
            }
            runCatching { proc.outputStream.close() }
            try {
                val finished = proc.waitFor(remainingMs.coerceAtMost(1500L), java.util.concurrent.TimeUnit.MILLISECONDS)
                if (!finished) {
                    runCatching { proc.destroyForcibly() }
                    continue
                }
                val out = runCatching {
                    proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrDefault("")
                if (proc.exitValue() == 0 && out.contains("uid=0")) {
                    return true
                }
            } catch (_: Throwable) {
                runCatching { proc.destroyForcibly() }
            } finally {
                runCatching { proc.inputStream.close() }
            }
        }
        return false
    }

    suspend fun restart(target: RestartTarget, activeScopes: List<String> = emptyList()): RestartResult =
        withContext(Dispatchers.IO) {
            val cmd = if (target == RestartTarget.ALL_SCOPES && activeScopes.isNotEmpty()) {
                val validPkgs = activeScopes
                    .map { it.trim() }
                    .filter {
                        it.isNotEmpty() &&
                            it != "android" &&
                            it != "system" &&
                            it != "com.eggfine.hypergo" &&
                            SAFE_PACKAGE_REGEX.matches(it)
                    }
                    .distinct()
                val appCmds = validPkgs
                    .filter { it != "com.android.systemui" }
                    .map { "am force-stop $it" }
                val sysUiCmd = if (validPkgs.contains("com.android.systemui")) {
                    listOf("($KILL_SYSTEM_UI_CMD)")
                } else {
                    emptyList()
                }
                (appCmds + sysUiCmd).joinToString("; ").ifBlank { "true" }
            } else {
                target.command
            }
            runSuCommand(cmd, HyperGoApp.str(target.labelRes))
        }

    suspend fun restartSinglePackage(packageName: String): RestartResult = withContext(Dispatchers.IO) {
        val pkg = packageName.trim()
        if (pkg == "system" || pkg == "android") {
            return@withContext RestartResult(false, HyperGoApp.str(R.string.changes_system_framework_need_soft_reboot), isRootDenied = false)
        }
        if (!SAFE_PACKAGE_REGEX.matches(pkg)) {
            return@withContext RestartResult(false, HyperGoApp.str(R.string.invalid_package_name, pkg), isRootDenied = false)
        }
        val cmd = if (pkg == "com.android.systemui") {
            KILL_SYSTEM_UI_CMD
        } else {
            "am force-stop $pkg"
        }
        runSuCommand(cmd, HyperGoApp.str(R.string.restart_package, pkg))
    }

    /**
     * Force-stops `packageName` (and optionally relaunches its main launcher Activity) for the
     * in-page "立即重开生效" banner. Surfaces `isRootDenied = true` with manager-specific guidance
     * (e.g. SukiSU Ultra) when Superuser access has not been granted yet.
     */
    suspend fun forceStopAndRelaunch(
        context: Context,
        packageName: String,
        relaunch: Boolean = false
    ): RestartResult = withContext(Dispatchers.IO) {
        val pkg = packageName.trim()
        if (pkg == "system" || pkg == "android") {
            return@withContext RestartResult(false, HyperGoApp.str(R.string.changes_system_framework_need_soft_reboot), isRootDenied = false)
        }
        if (!SAFE_PACKAGE_REGEX.matches(pkg)) {
            return@withContext RestartResult(false, HyperGoApp.str(R.string.invalid_package_name, pkg), isRootDenied = false)
        }

        val detectedMgr = detectInstalledRootManager(context)
        val cmd = if (pkg == "com.android.systemui") {
            KILL_SYSTEM_UI_CMD
        } else if (relaunch && pkg != context.packageName) {
            "am force-stop $pkg; comp=\$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $pkg 2>/dev/null | tail -n 1); " +
                "if [ -n \"\$comp\" ] && echo \"\$comp\" | grep -q '/'; then am start -n \"\$comp\" >/dev/null 2>&1; fi"
        } else {
            "am force-stop $pkg"
        }

        val label = if (relaunch) HyperGoApp.str(R.string.reopen_and_launch_package, pkg) else HyperGoApp.str(R.string.reopen_package, pkg)
        val stopResult = runSuCommand(cmd, label, detectedMgr?.displayName)
        if (!stopResult.success) {
            return@withContext stopResult
        }

        if (relaunch && pkg != "com.android.systemui" && pkg != context.packageName) {
            runCatching {
                context.packageManager.getLaunchIntentForPackage(pkg)
                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ?.let { context.startActivity(it) }
            }
        }
        stopResult
    }

    private fun isPackageVisible(pm: PackageManager, candidate: RootManagerCandidate): Boolean {
        val hasPackageInfo = runCatching {
            pm.getPackageInfo(candidate.packageName, 0)
            true
        }.getOrDefault(false)
        if (hasPackageInfo) return true

        val hasLaunchIntent = runCatching {
            pm.getLaunchIntentForPackage(candidate.packageName) != null
        }.getOrDefault(false)
        if (hasLaunchIntent) return true

        for (cls in candidate.launcherActivities) {
            val resolved = runCatching {
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(candidate.packageName, cls))
                pm.resolveActivity(intent, 0) != null
            }.getOrDefault(false)
            if (resolved) return true
        }
        return false
    }

    private fun tryLaunchCandidate(
        context: Context,
        pm: PackageManager,
        packageName: String,
        launcherActivities: List<String>
    ): Boolean {
        val byPm = runCatching {
            val intent = pm.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (byPm) return true

        for (activityCls in launcherActivities) {
            val byExplicit = runCatching {
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(packageName, activityCls))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (byExplicit) return true
        }
        return false
    }

    private fun runSuCommand(
        cmd: String,
        label: String,
        managerNameHint: String? = null
    ): RestartResult {
        val res = DiagnosticTools.executeShell(cmd, useRoot = true, timeoutSec = 12)
        val mgrText = managerNameHint ?: "SukiSU Ultra / KernelSU / Magisk / APatch"
        return when (res.exitCode) {
            0 -> RestartResult(true, HyperGoApp.str(R.string.command_done, label), isRootDenied = false)
            DiagnosticTools.EXIT_SU_UNAVAILABLE -> RestartResult(
                success = false,
                message = HyperGoApp.str(R.string.root_access_denied, mgrText),
                isRootDenied = true
            )
            DiagnosticTools.EXIT_TIMEOUT -> RestartResult(
                success = false,
                message = HyperGoApp.str(R.string.command_timed_out_named, label),
                isRootDenied = false
            )
            else -> {
                val lower = res.output.lowercase()
                val denied = res.exitCode == 13 ||
                    res.exitCode == 1 ||
                    res.exitCode == 255 ||
                    lower.contains("permission denied") ||
                    lower.contains("not allowed") ||
                    lower.contains("denied") ||
                    !checkRootGrantedQuick()
                val hint = res.output.takeIf { it.isNotBlank() }?.take(60) ?: "exit=${res.exitCode}"
                if (denied) {
                    RestartResult(
                        success = false,
                        message = HyperGoApp.str(R.string.root_access_denied_detail, mgrText, hint),
                        isRootDenied = true
                    )
                } else {
                    RestartResult(
                        success = false,
                        message = HyperGoApp.str(R.string.command_failed_detail, hint),
                        isRootDenied = false
                    )
                }
            }
        }
    }
}
