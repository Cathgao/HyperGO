#include <android/binder_ibinder.h>
#include <android/binder_parcel.h>
#include <android/binder_status.h>
#include <android/log.h>
#include <dlfcn.h>
#include <elf.h>
#include <errno.h>
#include <fcntl.h>
#include <link.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

#include <atomic>
#include <chrono>
#include <condition_variable>
#include <mutex>

#include "dart_recents_locator.h"

#define LOG_TAG "HyperGO-Native"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// Official libxposed Native API ABI (compatible with API 100/101/102 native_init.list)
using HookFunType = int (*)(void *func, void *replace, void **backup);
using UnhookFunType = int (*)(void *func);
using NativeOnModuleLoaded = void (*)(const char *name, void *handle);

struct NativeAPIEntries {
    uint32_t version;
    HookFunType hook_func;
    UnhookFunType unhook_func;
};

using SetProgNameFn = void (*)(const char *);
using MadviseFn = int (*)(void *, size_t, int);
using ServiceManagerLookupFn = AIBinder *(*)(const char *);

// Must remain strictly within [FIRST_CALL_TRANSACTION (0x00000001), LAST_CALL_TRANSACTION (0x00FFFFFF)]
// because Android 17 libbinder_ndk AIBinder_transact rejects (code - 1) >= 0x00FFFFFF with STATUS_BAD_VALUE (-22).
constexpr uint32_t kTxCodeNativeCfg = 0x00484731U; // "HG1" (4736817)
constexpr int32_t kProtocolVersion = 1;
constexpr int32_t kFuseOpQuery = 0;
constexpr int32_t kFuseOpMarkTripped = 1;
constexpr int32_t kFuseOpReportStatus = 3;
constexpr const char *kWmsDescriptor = "android.view.IWindowManager";
constexpr const char *kInterfaceToken = "com.eggfine.hypergo.native.cfg";
constexpr const char *kTargetPkg = "com.miui.home";
constexpr const char *kHyosSpawnerExe = "/system_ext/bin/hyos_spawner";

constexpr uint32_t kCfgFileMagic = 0x48474331U; // "HGC1"
constexpr int64_t kFuseWindowSec = 30;
constexpr int32_t kFuseTripThreshold = 2;

// Home watcher polling. Library loads and config pushes wake the watcher at once (wake_home_watcher),
// so these intervals only bound how stale a missed event can get.
constexpr int kLibappFastPollMs = 150;           // first minute after process start
constexpr int kLibappFastPollAttempts = 400;
constexpr int kLibappSlowPollMs = 30000;         // afterwards (e.g. a launcher build without libapp.so)
constexpr int kConfigPollMinMs = 2000;           // after a change, or until system_server answers
constexpr int kConfigPollArmedMaxMs = 10000;     // patch armed: keep re-checking for reclaimed pages
constexpr int kConfigPollIdleMaxMs = 60000;      // patch off or declined: config only changes rarely
constexpr size_t kMaxDataScanBytes = 32U * 1024U * 1024U;
constexpr size_t kMaxInstrScanBytes = 64U * 1024U * 1024U;
constexpr size_t kMaxProtectedPages = 32;
constexpr size_t kMaxPatchSites = 24;

struct NativeHomeConfig {
    uint32_t magic = kCfgFileMagic;
    int32_t version = kProtocolVersion;
    int32_t module_enabled = 0;
    int32_t hide_recents_clear = 0;
    int32_t enable_zero_dex_patch = 0;
    int32_t safe_mode_fuse_enabled = 1;
    int32_t remote_fuse_tripped = 0;
    int32_t cache_epoch = 1;
    uint32_t crc32 = 0;
};

struct FuseState {
    int64_t last_arm_sec = 0;
    int32_t recent_crashes = 0;
    int32_t tripped = 0;
    char build_id[65] = {0};
};

struct ProtectedPage {
    uintptr_t start = 0;
    uintptr_t end = 0;
};

struct DartImageInfo {
    bool found = false;
    char path[256] = {0};
    uintptr_t base = 0;
    hypergo::ElfSegment segments[12];
    size_t segment_count = 0;
    uintptr_t dynamic_va = 0;
    size_t dynamic_size = 0;

    const char *instr_source = "none";
    uint32_t dynamic_sym_count = 0;
    char build_id[65] = {0};
    uintptr_t vm_data = 0;
    uintptr_t iso_data = 0;
    size_t iso_data_size = 0;
    uintptr_t vm_instr = 0;
    uintptr_t iso_instr = 0;
    size_t iso_instr_size = 0;

    size_t normal_clear_hits = 0;
    uintptr_t normal_clear_first_off = 0;
    size_t power_clear_hits = 0;
    uintptr_t power_clear_first_off = 0;
    size_t clear_anim_hits = 0;
    uintptr_t clear_anim_first_off = 0;
    size_t clear_entry_hits = 0;
    uintptr_t clear_entry_first_off = 0;
    size_t clear_asset_hits = 0;
    uintptr_t clear_asset_first_off = 0;

    hypergo::RecentsClearLocateResult locate{};
    hypergo::RecentsDisableClearLocateResult disable_locate{};
    hypergo::RecentsClearPatchSite active_sites[kMaxPatchSites];
    size_t active_site_count = 0;
    bool has_hide_clear = false;
    bool has_disable_clear = false;
};

struct PhdrSearchContext {
    uintptr_t target_symbol_addr = 0;
    DartImageInfo *out = nullptr;
};

struct PhdrSymSearchContext {
    const char *soname = nullptr;
    const char *symbol_name = nullptr;
    uintptr_t resolved_va = 0;
};

struct PatchWriteDiag {
    const char *mode = "none";
    int last_errno = 0;
};

// Global runtime state (PID-tagged atomics keep state 100% fork-safe across hyos_spawner children)
HookFunType g_hook_func = nullptr;
UnhookFunType g_unhook_func = nullptr;
uint32_t g_api_version = 0;
SetProgNameFn g_orig_setprogname = nullptr;
MadviseFn g_orig_madvise = nullptr;

std::atomic<ServiceManagerLookupFn> g_sm_check_fn{nullptr};
std::atomic<ServiceManagerLookupFn> g_sm_get_fn{nullptr};
std::atomic<const char *> g_sm_resolve_source{"none"};

std::atomic<bool> g_spawner_hooked{false};
std::atomic<pid_t> g_home_pid{0};
std::atomic<pid_t> g_ignored_pid{0};
std::atomic<pid_t> g_watcher_pid{0};
std::atomic<void *> g_libapp_dl_handle{nullptr};

std::mutex g_wake_mutex;
std::condition_variable g_wake_cv;
std::atomic<uint64_t> g_wake_epoch{0};

std::atomic<bool> g_madvise_guard_armed{false};
std::atomic<uint64_t> g_madvise_guard_hits{0};
std::atomic<size_t> g_protected_page_count{0};
ProtectedPage g_protected_pages[kMaxProtectedPages];
std::mutex g_madvise_mutex;

std::mutex g_binder_class_mutex;
AIBinder_Class *g_wms_binder_class = nullptr;

bool ends_with(const char *str, const char *suffix) {
    if (str == nullptr || suffix == nullptr) return false;
    const size_t slen = strlen(str);
    const size_t suflen = strlen(suffix);
    if (slen < suflen) return false;
    return memcmp(str + (slen - suflen), suffix, suflen) == 0;
}

bool is_libapp_soname_or_path(const char *name) {
    if (name == nullptr || name[0] == '\0') return false;
    // Strictly match Dart AOT Flutter snapshot (libapp.so) and NEVER Rust's libapp_launcher.so.
    return ends_with(name, "/libapp.so") || strcmp(name, "libapp.so") == 0;
}

const char *path_basename(const char *path) {
    if (path == nullptr || path[0] == '\0') return "none";
    const char *slash = strrchr(path, '/');
    return (slash != nullptr && slash[1] != '\0') ? (slash + 1) : path;
}

bool read_proc_exe(char *out, size_t cap) {
    if (out == nullptr || cap == 0) return false;
    out[0] = '\0';
    const ssize_t n = readlink("/proc/self/exe", out, cap - 1);
    if (n <= 0 || static_cast<size_t>(n) >= cap) {
        out[0] = '\0';
        return false;
    }
    out[n] = '\0';
    return true;
}

bool read_proc_cmdline(char *out, size_t cap) {
    if (out == nullptr || cap == 0) return false;
    out[0] = '\0';
    const int fd = open("/proc/self/cmdline", O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;
    const ssize_t n = read(fd, out, cap - 1);
    close(fd);
    if (n <= 0) {
        out[0] = '\0';
        return false;
    }
    out[n] = '\0';
    return out[0] != '\0';
}

bool is_spawner_token(const char *name) {
    if (name == nullptr || name[0] == '\0') return false;
    return strcmp(name, "hyos_spawner") == 0 ||
           strcmp(name, "usap64") == 0 ||
           strcmp(name, "usap32") == 0 ||
           strcmp(name, "zygote64") == 0 ||
           strcmp(name, "zygote") == 0 ||
           strcmp(name, "<pre-initialized>") == 0 ||
           strstr(name, "zygote_next") != nullptr ||
           strstr(name, "spawner") != nullptr;
}

bool is_miui_home_process() {
    const pid_t pid = getpid();
    if (g_home_pid.load(std::memory_order_acquire) == pid) {
        return true;
    }
    if (g_ignored_pid.load(std::memory_order_acquire) == pid) {
        return false;
    }

    char cmd[128] = {0};
    const bool has_cmd = read_proc_cmdline(cmd, sizeof(cmd));
    if (has_cmd && strcmp(cmd, kTargetPkg) == 0) {
        g_home_pid.store(pid, std::memory_order_release);
        return true;
    }

    const char *prog = getprogname();
    if (prog != nullptr && strcmp(prog, kTargetPkg) == 0) {
        g_home_pid.store(pid, std::memory_order_release);
        return true;
    }

    // Never cache a negative verdict while still running inside an unspecialized spawner.
    if (has_cmd && !is_spawner_token(cmd) &&
        (prog == nullptr || !is_spawner_token(prog))) {
        g_ignored_pid.store(pid, std::memory_order_release);
    }
    return false;
}

bool is_hyos_spawner_process(const char *exe_buf, const char *cmd_buf) {
    if (cmd_buf != nullptr && strcmp(cmd_buf, kTargetPkg) == 0) {
        return false;
    }
    const char *prog = getprogname();
    if (prog != nullptr && strcmp(prog, kTargetPkg) == 0) {
        return false;
    }
    if (exe_buf != nullptr &&
        (strcmp(exe_buf, kHyosSpawnerExe) == 0 ||
         ends_with(exe_buf, "/hyos_spawner") ||
         strstr(exe_buf, "zygote_next") != nullptr)) {
        return true;
    }
    if (is_spawner_token(cmd_buf)) {
        return true;
    }
    if (prog != nullptr && is_spawner_token(prog)) {
        return true;
    }
    return false;
}

uint32_t compute_crc32(const uint8_t *data, size_t len) {
    uint32_t crc = 0xFFFFFFFFU;
    for (size_t i = 0; i < len; ++i) {
        crc ^= data[i];
        for (int b = 0; b < 8; ++b) {
            const uint32_t mask = -(crc & 1U);
            crc = (crc >> 1U) ^ (0xEDB88320U & mask);
        }
    }
    return ~crc;
}

uint32_t config_checksum(const NativeHomeConfig &cfg) {
    return compute_crc32(
        reinterpret_cast<const uint8_t *>(&cfg),
        offsetof(NativeHomeConfig, crc32)
    );
}

int64_t now_epoch_sec() {
    struct timespec ts {};
    if (clock_gettime(CLOCK_REALTIME, &ts) == 0) {
        return static_cast<int64_t>(ts.tv_sec);
    }
    return 0;
}

bool resolve_cache_dir(char *out_dir, size_t out_size) {
    static const char *kCandidates[] = {
        "/data/user_de/0/com.miui.home/cache",
        "/data/user/0/com.miui.home/cache",
        "/data/user_de/0/com.miui.home/code_cache",
        "/data/user/0/com.miui.home/code_cache"
    };
    for (const char *dir : kCandidates) {
        struct stat st {};
        if (stat(dir, &st) == 0 && S_ISDIR(st.st_mode) && access(dir, W_OK) == 0) {
            snprintf(out_dir, out_size, "%s", dir);
            return true;
        }
        if (mkdir(dir, 0700) == 0 || errno == EEXIST) {
            if (stat(dir, &st) == 0 && S_ISDIR(st.st_mode) && access(dir, W_OK) == 0) {
                snprintf(out_dir, out_size, "%s", dir);
                return true;
            }
        }
    }
    return false;
}

bool write_file_atomic(const char *path, const void *bytes, size_t size) {
    char tmp_path[320];
    snprintf(tmp_path, sizeof(tmp_path), "%s.%d.tmp", path, static_cast<int>(getpid()));
    const int fd = open(tmp_path, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
    if (fd < 0) return false;

    const auto *ptr = static_cast<const uint8_t *>(bytes);
    size_t remaining = size;
    bool ok = true;
    while (remaining > 0) {
        const ssize_t written = write(fd, ptr, remaining);
        if (written <= 0) {
            if (errno == EINTR) continue;
            ok = false;
            break;
        }
        ptr += written;
        remaining -= static_cast<size_t>(written);
    }
    if (ok) {
        fsync(fd);
    }
    close(fd);

    if (!ok || rename(tmp_path, path) != 0) {
        unlink(tmp_path);
        return false;
    }
    return true;
}

bool load_cached_config(const char *cache_dir, NativeHomeConfig *out_cfg) {
    char path[320];
    snprintf(path, sizeof(path), "%s/hypergo_native_cfg.bin", cache_dir);
    const int fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;

    NativeHomeConfig tmp {};
    const ssize_t n = read(fd, &tmp, sizeof(tmp));
    close(fd);
    if (n != static_cast<ssize_t>(sizeof(tmp))) return false;
    if (tmp.magic != kCfgFileMagic || tmp.version != kProtocolVersion) return false;
    if (tmp.crc32 != config_checksum(tmp)) return false;

    *out_cfg = tmp;
    return true;
}

void save_cached_config(const char *cache_dir, NativeHomeConfig cfg) {
    cfg.magic = kCfgFileMagic;
    cfg.version = kProtocolVersion;
    cfg.crc32 = config_checksum(cfg);
    char path[320];
    snprintf(path, sizeof(path), "%s/hypergo_native_cfg.bin", cache_dir);
    write_file_atomic(path, &cfg, sizeof(cfg));
}

void *dummy_binder_on_create(void *args) { return args; }
void dummy_binder_on_destroy(void *user_data) { (void)user_data; }
binder_status_t dummy_binder_on_transact(
    AIBinder *binder,
    transaction_code_t code,
    const AParcel *in,
    AParcel *out
) {
    (void)binder;
    (void)code;
    (void)in;
    (void)out;
    return STATUS_UNKNOWN_TRANSACTION;
}

AIBinder_Class *get_wms_binder_class() {
    std::lock_guard<std::mutex> guard(g_binder_class_mutex);
    if (g_wms_binder_class == nullptr) {
        g_wms_binder_class = AIBinder_Class_define(
            kWmsDescriptor,
            dummy_binder_on_create,
            dummy_binder_on_destroy,
            dummy_binder_on_transact
        );
    }
    return g_wms_binder_class;
}

bool matches_soname(const char *dlpi_name, const char *soname) {
    if (dlpi_name == nullptr || soname == nullptr || soname[0] == '\0') return false;
    const size_t nlen = strlen(dlpi_name);
    const size_t slen = strlen(soname);
    if (nlen < slen) return false;
    if (memcmp(dlpi_name + (nlen - slen), soname, slen) != 0) return false;
    return nlen == slen || dlpi_name[nlen - slen - 1] == '/';
}

int phdr_find_exported_symbol(struct dl_phdr_info *info, size_t size, void *data) {
    (void)size;
    auto *ctx = static_cast<PhdrSymSearchContext *>(data);
    if (ctx == nullptr || info == nullptr || !matches_soname(info->dlpi_name, ctx->soname)) {
        return 0;
    }

    const uintptr_t base = static_cast<uintptr_t>(info->dlpi_addr);
    hypergo::ElfSegment segs[16];
    size_t seg_count = 0;
    uintptr_t dynamic_va = 0;
    size_t dynamic_sz = 0;

    for (int i = 0; i < info->dlpi_phnum; ++i) {
        const ElfW(Phdr) &ph = info->dlpi_phdr[i];
        if (ph.p_type == PT_LOAD && ph.p_memsz != 0 && seg_count < 16) {
            segs[seg_count].start = base + static_cast<uintptr_t>(ph.p_vaddr);
            segs[seg_count].end = segs[seg_count].start + static_cast<uintptr_t>(ph.p_memsz);
            segs[seg_count].flags = ph.p_flags;
            seg_count++;
        } else if (ph.p_type == PT_DYNAMIC && ph.p_memsz != 0) {
            dynamic_va = base + static_cast<uintptr_t>(ph.p_vaddr);
            dynamic_sz = static_cast<size_t>(ph.p_memsz);
        }
    }

    const uintptr_t sym_va = hypergo::resolve_symbol_from_dynamic(
        base,
        segs,
        seg_count,
        dynamic_va,
        dynamic_sz,
        ctx->symbol_name,
        hypergo::kElfPfR | hypergo::kElfPfX
    );
    if (sym_va != 0) {
        ctx->resolved_va = sym_va;
        return 1;
    }
    return 0;
}

void *resolve_symbol_in_loaded_so(
    const char *soname,
    const char *sym_name,
    const char **out_source
) {
    // 1. Primary: pure dlopen-free in-memory ELF PT_DYNAMIC lookup via dl_iterate_phdr.
    // Completely immune to Android Bionic RTLD_LOCAL / non-default LSPosed linker namespaces.
    if (soname != nullptr && sym_name != nullptr) {
        PhdrSymSearchContext ctx {};
        ctx.soname = soname;
        ctx.symbol_name = sym_name;
        dl_iterate_phdr(phdr_find_exported_symbol, &ctx);
        if (ctx.resolved_va != 0) {
            if (out_source != nullptr) *out_source = "pt_dynamic";
            return reinterpret_cast<void *>(ctx.resolved_va);
        }
    }

    // 2. Fallback: RTLD_NEXT walks our own DT_NEEDED chain directly.
    void *sym = dlsym(RTLD_NEXT, sym_name);
    if (sym != nullptr) {
        if (out_source != nullptr) *out_source = "rtld_next";
        return sym;
    }

    // 3. Final fallback: RTLD_DEFAULT (global namespace).
    sym = dlsym(RTLD_DEFAULT, sym_name);
    if (sym != nullptr) {
        if (out_source != nullptr) *out_source = "rtld_default";
        return sym;
    }

    if (out_source != nullptr) *out_source = "missing";
    return nullptr;
}

ServiceManagerLookupFn resolve_service_manager_lookup(const char *sym_name, const char **out_source) {
    void *sym = resolve_symbol_in_loaded_so("libbinder_ndk.so", sym_name, out_source);
    return sym != nullptr ? reinterpret_cast<ServiceManagerLookupFn>(sym) : nullptr;
}

AIBinder *lookup_system_service(const char *service_name, const char **out_err) {
    ServiceManagerLookupFn check_fn = g_sm_check_fn.load(std::memory_order_acquire);
    ServiceManagerLookupFn get_fn = g_sm_get_fn.load(std::memory_order_acquire);
    if (check_fn == nullptr && get_fn == nullptr) {
        const char *src_check = "missing";
        const char *src_get = "missing";
        check_fn = resolve_service_manager_lookup("AServiceManager_checkService", &src_check);
        get_fn = resolve_service_manager_lookup("AServiceManager_getService", &src_get);
        if (check_fn != nullptr) {
            g_sm_check_fn.store(check_fn, std::memory_order_release);
            g_sm_resolve_source.store(src_check, std::memory_order_release);
        }
        if (get_fn != nullptr) {
            g_sm_get_fn.store(get_fn, std::memory_order_release);
            if (check_fn == nullptr) {
                g_sm_resolve_source.store(src_get, std::memory_order_release);
            }
        }
    }
    if (check_fn == nullptr && get_fn == nullptr) {
        *out_err = "servicemanager_symbol_missing";
        return nullptr;
    }

    AIBinder *binder = nullptr;
    if (check_fn != nullptr) {
        binder = check_fn(service_name);
    }
    if (binder == nullptr && get_fn != nullptr) {
        binder = get_fn(service_name);
    }
    if (binder == nullptr) {
        *out_err = "window_service_null";
    }
    return binder;
}

bool prepare_wms_transaction(
    int32_t fuse_op,
    AIBinder **out_binder,
    AParcel **out_in,
    const char **out_err,
    int32_t *out_status_code
) {
    AIBinder *binder = lookup_system_service("window", out_err);
    if (binder == nullptr) {
        return false;
    }

    // Critical Android libbinder_ndk invariant:
    // If another library in com.miui.home (e.g. libhyper_os_ui_public.so) already associated
    // the "window" AIBinder* with android.view.IWindowManager, calling AIBinder_associateClass
    // again with our own AIBinder_Class* returns false. Always inspect AIBinder_getClass first.
    const AIBinder_Class *existing_cls = AIBinder_getClass(binder);
    if (existing_cls != nullptr) {
        const char *desc = AIBinder_Class_getDescriptor(existing_cls);
        if (desc == nullptr || strcmp(desc, kWmsDescriptor) != 0) {
            AIBinder_decStrong(binder);
            *out_err = "existing_class_mismatch";
            return false;
        }
    } else {
        AIBinder_Class *wm_cls = get_wms_binder_class();
        if (wm_cls == nullptr || !AIBinder_associateClass(binder, wm_cls)) {
            AIBinder_decStrong(binder);
            *out_err = "associate_class_failed";
            return false;
        }
    }

    AParcel *in = nullptr;
    binder_status_t status = AIBinder_prepareTransaction(binder, &in);
    if (status != STATUS_OK || in == nullptr) {
        if (out_status_code != nullptr) *out_status_code = static_cast<int32_t>(status);
        if (in != nullptr) AParcel_delete(in);
        AIBinder_decStrong(binder);
        *out_err = "prepare_tx_failed";
        return false;
    }

    status = AParcel_writeString(in, kInterfaceToken, static_cast<int32_t>(strlen(kInterfaceToken)));
    if (status == STATUS_OK) status = AParcel_writeInt32(in, kProtocolVersion);
    if (status == STATUS_OK) status = AParcel_writeInt32(in, fuse_op);

    if (status != STATUS_OK) {
        if (out_status_code != nullptr) *out_status_code = static_cast<int32_t>(status);
        AParcel_delete(in);
        AIBinder_decStrong(binder);
        *out_err = "write_parcel_failed";
        return false;
    }

    *out_binder = binder;
    *out_in = in;
    return true;
}

bool query_config_via_wms_binder(
    int32_t fuse_op,
    NativeHomeConfig *out_cfg,
    const char **out_err,
    int32_t *out_status_code
) {
    if (out_status_code != nullptr) *out_status_code = 0;

    AIBinder *binder = nullptr;
    AParcel *in = nullptr;
    if (!prepare_wms_transaction(fuse_op, &binder, &in, out_err, out_status_code)) {
        return false;
    }

    AParcel *out = nullptr;
    const binder_status_t status = AIBinder_transact(binder, kTxCodeNativeCfg, &in, &out, 0);
    if (in != nullptr) {
        AParcel_delete(in);
    }
    AIBinder_decStrong(binder);

    if (status != STATUS_OK || out == nullptr) {
        if (out_status_code != nullptr) *out_status_code = static_cast<int32_t>(status);
        if (out != nullptr) AParcel_delete(out);
        *out_err = "transact_failed";
        return false;
    }

    int32_t ex_code = -1;
    NativeHomeConfig parsed {};
    bool ok = AParcel_readInt32(out, &ex_code) == STATUS_OK && ex_code == 0;
    if (ok) ok = AParcel_readInt32(out, &parsed.version) == STATUS_OK && parsed.version == kProtocolVersion;
    if (ok) ok = AParcel_readInt32(out, &parsed.module_enabled) == STATUS_OK;
    if (ok) ok = AParcel_readInt32(out, &parsed.hide_recents_clear) == STATUS_OK;
    if (ok) ok = AParcel_readInt32(out, &parsed.enable_zero_dex_patch) == STATUS_OK;
    if (ok) ok = AParcel_readInt32(out, &parsed.safe_mode_fuse_enabled) == STATUS_OK;
    if (ok) ok = AParcel_readInt32(out, &parsed.remote_fuse_tripped) == STATUS_OK;
    if (ok) ok = AParcel_readInt32(out, &parsed.cache_epoch) == STATUS_OK;
    AParcel_delete(out);

    if (!ok) {
        if (out_status_code != nullptr) *out_status_code = ex_code;
        *out_err = "reply_decode_failed";
        return false;
    }
    parsed.magic = kCfgFileMagic;
    parsed.crc32 = config_checksum(parsed);
    *out_cfg = parsed;
    *out_err = "ok";
    return true;
}

bool report_status_via_wms_binder(const char *status_summary) {
    if (status_summary == nullptr || status_summary[0] == '\0') return false;
    const char *err = nullptr;
    int32_t rc = 0;
    AIBinder *binder = nullptr;
    AParcel *in = nullptr;
    if (!prepare_wms_transaction(kFuseOpReportStatus, &binder, &in, &err, &rc)) {
        return false;
    }

    binder_status_t status = AParcel_writeString(
        in,
        status_summary,
        static_cast<int32_t>(strlen(status_summary))
    );
    AParcel *out = nullptr;
    if (status == STATUS_OK) {
        status = AIBinder_transact(binder, kTxCodeNativeCfg, &in, &out, 0);
    }
    if (in != nullptr) AParcel_delete(in);
    if (out != nullptr) AParcel_delete(out);
    AIBinder_decStrong(binder);
    return status == STATUS_OK;
}

bool load_fuse_state(const char *cache_dir, FuseState *state) {
    char path[320];
    snprintf(path, sizeof(path), "%s/hypergo_native_fuse", cache_dir);
    FILE *fp = fopen(path, "r");
    if (fp == nullptr) return false;

    char line[160];
    while (fgets(line, sizeof(line), fp) != nullptr) {
        char *eq = strchr(line, '=');
        if (eq == nullptr) continue;
        *eq = '\0';
        char *val = eq + 1;
        size_t vlen = strlen(val);
        while (vlen > 0 && (val[vlen - 1] == '\n' || val[vlen - 1] == '\r')) {
            val[--vlen] = '\0';
        }
        if (strcmp(line, "last_arm_sec") == 0) {
            state->last_arm_sec = strtoll(val, nullptr, 10);
        } else if (strcmp(line, "recent_crashes") == 0) {
            state->recent_crashes = static_cast<int32_t>(strtol(val, nullptr, 10));
        } else if (strcmp(line, "tripped") == 0) {
            state->tripped = static_cast<int32_t>(strtol(val, nullptr, 10));
        } else if (strcmp(line, "build_id") == 0) {
            snprintf(state->build_id, sizeof(state->build_id), "%s", val);
        }
    }
    fclose(fp);
    return true;
}

void save_fuse_state(const char *cache_dir, const FuseState &state) {
    char path[320];
    snprintf(path, sizeof(path), "%s/hypergo_native_fuse", cache_dir);
    char buf[256];
    const int n = snprintf(
        buf,
        sizeof(buf),
        "last_arm_sec=%lld\nrecent_crashes=%d\ntripped=%d\nbuild_id=%s\n",
        static_cast<long long>(state.last_arm_sec),
        state.recent_crashes,
        state.tripped,
        state.build_id
    );
    if (n > 0) {
        write_file_atomic(path, buf, static_cast<size_t>(n));
    }
}

bool range_has_flags(const DartImageInfo &img, uintptr_t addr, size_t len, uint32_t req_flags) {
    return hypergo::detail::elf_range_has_flags(img.segments, img.segment_count, addr, len, req_flags);
}

size_t segment_remaining_bytes(const DartImageInfo &img, uintptr_t addr, uint32_t req_flags, size_t cap) {
    const size_t avail = hypergo::detail::elf_segment_remaining(img.segments, img.segment_count, addr, req_flags);
    return avail < cap ? avail : cap;
}

size_t count_mem_pattern(
    const uint8_t *haystack,
    size_t haystack_len,
    uintptr_t haystack_va,
    uintptr_t image_base,
    const char *needle,
    uintptr_t *first_rel_off
) {
    const size_t nlen = strlen(needle);
    if (nlen == 0 || haystack_len < nlen) return 0;

    size_t hits = 0;
    size_t pos = 0;
    while (pos + nlen <= haystack_len) {
        const void *found = memmem(haystack + pos, haystack_len - pos, needle, nlen);
        if (found == nullptr) break;
        const size_t offset = static_cast<size_t>(static_cast<const uint8_t *>(found) - haystack);
        if (hits == 0 && first_rel_off != nullptr) {
            *first_rel_off = (haystack_va + offset) - image_base;
        }
        hits++;
        pos = offset + nlen;
    }
    return hits;
}

bool should_probe_phdr_for_dart_aot(const char *name, bool has_target_sym) {
    if (has_target_sym) return true;
    if (name == nullptr || name[0] == '\0') return false;
    if (is_libapp_soname_or_path(name)) return true;
    // Skip Rust backend & standard system/APEX/vendor libraries to keep polling microseconds-fast,
    // while still discovering Dart AOT snapshots inside app/product/system_ext APKs if renamed.
    if (ends_with(name, "/libapp_launcher.so") || strcmp(name, "libapp_launcher.so") == 0) {
        return false;
    }
    if (strncmp(name, "/apex/", 6) == 0 ||
        strncmp(name, "/vendor/", 8) == 0 ||
        strncmp(name, "/system/lib64/", 14) == 0 ||
        strncmp(name, "/system/framework/", 18) == 0) {
        return false;
    }
    return strstr(name, "MiuiHome") != nullptr ||
           strstr(name, "com.miui.home") != nullptr ||
           strstr(name, "libapp") != nullptr;
}

int phdr_find_home_libapp(struct dl_phdr_info *info, size_t size, void *data) {
    (void)size;
    auto *ctx = static_cast<PhdrSearchContext *>(data);
    if (ctx == nullptr || ctx->out == nullptr || info == nullptr) return 0;

    bool sym_addr_in_image = false;
    const uintptr_t base = static_cast<uintptr_t>(info->dlpi_addr);
    if (ctx->target_symbol_addr != 0) {
        for (int i = 0; i < info->dlpi_phnum; ++i) {
            const ElfW(Phdr) &ph = info->dlpi_phdr[i];
            if (ph.p_type != PT_LOAD || ph.p_memsz == 0) continue;
            const uintptr_t start = base + static_cast<uintptr_t>(ph.p_vaddr);
            const uintptr_t end = start + static_cast<uintptr_t>(ph.p_memsz);
            if (ctx->target_symbol_addr >= start && ctx->target_symbol_addr < end) {
                sym_addr_in_image = true;
                break;
            }
        }
    }

    if (!should_probe_phdr_for_dart_aot(info->dlpi_name, sym_addr_in_image)) {
        return 0;
    }

    hypergo::ElfSegment segs[12];
    size_t seg_count = 0;
    uintptr_t dynamic_va = 0;
    size_t dynamic_size = 0;
    for (int i = 0; i < info->dlpi_phnum; ++i) {
        const ElfW(Phdr) &ph = info->dlpi_phdr[i];
        if (ph.p_type == PT_LOAD && ph.p_memsz != 0) {
            if (seg_count < 12) {
                segs[seg_count].start = base + static_cast<uintptr_t>(ph.p_vaddr);
                segs[seg_count].end = segs[seg_count].start + static_cast<uintptr_t>(ph.p_memsz);
                segs[seg_count].flags = ph.p_flags;
                seg_count++;
            }
        } else if (ph.p_type == PT_DYNAMIC && ph.p_memsz != 0) {
            dynamic_va = base + static_cast<uintptr_t>(ph.p_vaddr);
            dynamic_size = static_cast<size_t>(ph.p_memsz);
        }
    }

    // Critical invariant: ONLY accept a mapped image whose PT_DYNAMIC genuinely exports
    // `_kDartIsolateSnapshotInstructions` in an executable segment (immune to Rust's
    // `libapp_launcher.so` or any helper library loaded before Flutter maps `libapp.so`).
    hypergo::DartElfSymbols probe_syms {};
    if (!hypergo::resolve_dart_symbols_from_dynamic(
            base, segs, seg_count, dynamic_va, dynamic_size, &probe_syms) ||
        probe_syms.iso_instr_va == 0 ||
        !hypergo::detail::elf_range_has_flags(
            segs, seg_count, probe_syms.iso_instr_va, 4U, hypergo::kElfPfR | hypergo::kElfPfX)) {
        return 0;
    }

    DartImageInfo *out = ctx->out;
    out->found = true;
    out->base = base;
    snprintf(out->path, sizeof(out->path), "%s", info->dlpi_name ? info->dlpi_name : "");
    out->segment_count = seg_count;
    for (size_t i = 0; i < seg_count; ++i) {
        out->segments[i] = segs[i];
    }
    out->dynamic_va = dynamic_va;
    out->dynamic_size = dynamic_size;
    return 1;
}

void inspect_dart_aot_image(DartImageInfo *img) {
    if (img == nullptr || !img->found) return;

    // Pure dlopen-free in-memory ELF PT_DYNAMIC symbol resolution (immune to Android linker namespaces).
    hypergo::DartElfSymbols syms {};
    hypergo::resolve_dart_symbols_from_dynamic(
        img->base,
        img->segments,
        img->segment_count,
        img->dynamic_va,
        img->dynamic_size,
        &syms
    );
    img->dynamic_sym_count = syms.sym_count;

    if (syms.build_id_va != 0 && range_has_flags(*img, syms.build_id_va, 32, PF_R)) {
        const auto *bytes = reinterpret_cast<const uint8_t *>(syms.build_id_va);
        for (int i = 0; i < 32; ++i) {
            snprintf(img->build_id + (i * 2), 3, "%02x", bytes[i]);
        }
        img->build_id[64] = '\0';
    }

    img->vm_data = syms.vm_data_va;
    img->iso_data = syms.iso_data_va;
    img->vm_instr = syms.vm_instr_va;
    img->iso_instr = syms.iso_instr_va;

    if (img->iso_data != 0) {
        const size_t max_data = segment_remaining_bytes(*img, img->iso_data, PF_R, kMaxDataScanBytes);
        img->iso_data_size = (syms.iso_data_size > 0 && syms.iso_data_size < max_data)
            ? syms.iso_data_size
            : max_data;
        if (img->iso_data_size > 0) {
            const auto *buf = reinterpret_cast<const uint8_t *>(img->iso_data);
            img->normal_clear_hits = count_mem_pattern(
                buf, img->iso_data_size, img->iso_data, img->base,
                "NormalClearButton", &img->normal_clear_first_off
            );
            img->power_clear_hits = count_mem_pattern(
                buf, img->iso_data_size, img->iso_data, img->base,
                "PowerClearButton", &img->power_clear_first_off
            );
            img->clear_anim_hits = count_mem_pattern(
                buf, img->iso_data_size, img->iso_data, img->base,
                "ClearAnimationWidget", &img->clear_anim_first_off
            );
            img->clear_entry_hits = count_mem_pattern(
                buf, img->iso_data_size, img->iso_data, img->base,
                "_clearButtonEntry", &img->clear_entry_first_off
            );
            img->clear_asset_hits = count_mem_pattern(
                buf, img->iso_data_size, img->iso_data, img->base,
                "btn_clear_all_night.webp", &img->clear_asset_first_off
            );
        }
    }

    if (img->iso_instr != 0 && (img->iso_instr & 3U) == 0 && img->iso_instr >= img->base) {
        const size_t max_instr = segment_remaining_bytes(*img, img->iso_instr, PF_R | PF_X, kMaxInstrScanBytes);
        img->iso_instr_size = (syms.iso_instr_size > 0 && syms.iso_instr_size < max_instr)
            ? syms.iso_instr_size
            : max_instr;
        img->instr_source = "pt_dynamic";
    } else {
        // Fallback: scan the largest executable PT_LOAD segment directly without relying on any symbols.
        uintptr_t best_start = 0;
        size_t best_size = 0;
        for (size_t i = 0; i < img->segment_count; ++i) {
            const auto &seg = img->segments[i];
            if ((seg.flags & (PF_R | PF_X)) == (PF_R | PF_X) && seg.end > seg.start) {
                const size_t seg_sz = seg.end - seg.start;
                if (seg_sz > best_size) {
                    best_start = seg.start;
                    best_size = seg_sz;
                }
            }
        }
        if (best_start != 0 && (best_start & 3U) == 0 && best_start >= img->base) {
            img->iso_instr = best_start;
            img->iso_instr_size = best_size < kMaxInstrScanBytes ? best_size : kMaxInstrScanBytes;
            img->instr_source = "pt_load_rx_fallback";
        }
    }

    img->active_site_count = 0;
    img->has_hide_clear = false;
    img->has_disable_clear = false;

    if (img->iso_instr != 0 && img->iso_instr_size >= 34U * sizeof(uint32_t)) {
        const size_t word_count = img->iso_instr_size / sizeof(uint32_t);
        const auto *insns = reinterpret_cast<const uint32_t *>(img->iso_instr);
        const uint64_t instr_rva = static_cast<uint64_t>(img->iso_instr - img->base);

        if (hypergo::locate_recents_disable_clear_sites(insns, word_count, instr_rva, &img->disable_locate) &&
            img->disable_locate.patch_candidates == 1) {
            const size_t need = img->disable_locate.overlay_call_count + 4U;
            if (img->active_site_count + need <= kMaxPatchSites) {
                for (size_t c = 0; c < img->disable_locate.overlay_call_count; ++c) {
                    img->active_sites[img->active_site_count++] = img->disable_locate.overlay_call_sites[c];
                }
                for (size_t w = 0; w < 4U; ++w) {
                    img->active_sites[img->active_site_count++] = img->disable_locate.fold_early_ret_sites[w];
                }
                img->has_disable_clear = true;
            }
        }

        if (hypergo::locate_recents_hide_clear_sites(insns, word_count, instr_rva, &img->locate) &&
            img->locate.patch_candidates == 1) {
            if (img->active_site_count + 3U <= kMaxPatchSites) {
                img->active_sites[img->active_site_count++] = img->locate.site1_early_return;
                img->active_sites[img->active_site_count++] = img->locate.site2_branch_hide;
                img->active_sites[img->active_site_count++] = img->locate.site3_init_call;
                img->has_hide_clear = true;
            }
        }
    }

    LOGI(
        "event=native_libapp_inspected src=%s dynSyms=%u base=0x%lx iso_instr=0x%lx size=%zu "
        "buildId=%.16s hide_cand=%u dis_cand=%u ov_calls=%zu active_sites=%zu "
        "sync=0x%llx init=0x%llx ov=0x%llx fold=0x%llx",
        img->instr_source,
        img->dynamic_sym_count,
        static_cast<unsigned long>(img->base),
        static_cast<unsigned long>(img->iso_instr >= img->base ? img->iso_instr - img->base : 0),
        img->iso_instr_size,
        img->build_id[0] ? img->build_id : "none",
        img->locate.patch_candidates,
        img->disable_locate.patch_candidates,
        img->disable_locate.overlay_call_count,
        img->active_site_count,
        static_cast<unsigned long long>(img->locate.sync_rva),
        static_cast<unsigned long long>(img->locate.init_rva),
        static_cast<unsigned long long>(img->disable_locate.overlay_fn_rva),
        static_cast<unsigned long long>(img->disable_locate.fold_fn_rva)
    );
}

void register_protected_page(uintptr_t addr) {
    if (addr == 0) return;
    const long ps_raw = sysconf(_SC_PAGESIZE);
    const size_t page_size = ps_raw > 0 ? static_cast<size_t>(ps_raw) : 4096U;
    const uintptr_t mask = ~(static_cast<uintptr_t>(page_size) - 1U);
    const uintptr_t p_start = addr & mask;
    const uintptr_t p_end = p_start + page_size;

    std::lock_guard<std::mutex> guard(g_madvise_mutex);
    const size_t count = g_protected_page_count.load(std::memory_order_relaxed);
    for (size_t i = 0; i < count; ++i) {
        if (g_protected_pages[i].start == p_start && g_protected_pages[i].end == p_end) {
            return;
        }
    }
    if (count >= kMaxProtectedPages) return;

    size_t insert_at = count;
    while (insert_at > 0 && g_protected_pages[insert_at - 1].start > p_start) {
        g_protected_pages[insert_at] = g_protected_pages[insert_at - 1];
        --insert_at;
    }
    g_protected_pages[insert_at].start = p_start;
    g_protected_pages[insert_at].end = p_end;
    g_protected_page_count.store(count + 1, std::memory_order_release);
}

int hook_madvise(void *addr, size_t length, int advice) {
    if (g_orig_madvise == nullptr) return 0;

    const bool is_reclaim =
        advice == MADV_DONTNEED ||
        advice == MADV_REMOVE
#ifdef MADV_PAGEOUT
        || advice == MADV_PAGEOUT
#endif
        ;

    if (is_reclaim && length > 0 && g_madvise_guard_armed.load(std::memory_order_acquire)) {
        const uintptr_t req_start = reinterpret_cast<uintptr_t>(addr);
        if (req_start <= UINTPTR_MAX - length) {
            const uintptr_t req_end = req_start + length;
            ProtectedPage pages_copy[kMaxProtectedPages];
            size_t count = 0;
            {
                std::lock_guard<std::mutex> guard(g_madvise_mutex);
                count = g_protected_page_count.load(std::memory_order_relaxed);
                for (size_t i = 0; i < count; ++i) {
                    pages_copy[i] = g_protected_pages[i];
                }
            }

            bool any_overlap = false;
            for (size_t i = 0; i < count; ++i) {
                if (req_end > pages_copy[i].start && req_start < pages_copy[i].end) {
                    any_overlap = true;
                    break;
                }
            }

            if (any_overlap) {
                g_madvise_guard_hits.fetch_add(1, std::memory_order_relaxed);
                uintptr_t cur = req_start;
                int last_rc = 0;
                for (size_t i = 0; i < count && cur < req_end; ++i) {
                    const uintptr_t ps = pages_copy[i].start;
                    const uintptr_t pe = pages_copy[i].end;
                    if (pe <= cur) continue;
                    if (ps >= req_end) break;
                    if (ps > cur) {
                        const int rc = g_orig_madvise(reinterpret_cast<void *>(cur), ps - cur, advice);
                        if (rc != 0) last_rc = rc;
                    }
                    cur = (pe > cur) ? pe : cur;
                }
                if (cur < req_end) {
                    const int rc = g_orig_madvise(reinterpret_cast<void *>(cur), req_end - cur, advice);
                    if (rc != 0) last_rc = rc;
                }
                return last_rc;
            }
        }
    }

    return g_orig_madvise(addr, length, advice);
}

bool install_madvise_guard() {
    if (g_madvise_guard_armed.load(std::memory_order_acquire)) {
        return true;
    }
    if (g_hook_func == nullptr) return false;
    const char *madv_src = nullptr;
    void *sym = resolve_symbol_in_loaded_so("libc.so", "madvise", &madv_src);
    if (sym == nullptr) return false;
    void *backup = nullptr;
    if (g_hook_func(sym, reinterpret_cast<void *>(hook_madvise), &backup) == 0 && backup != nullptr) {
        g_orig_madvise = reinterpret_cast<MadviseFn>(backup);
        g_madvise_guard_armed.store(true, std::memory_order_release);
        return true;
    }
    return false;
}

bool patch_page_sites(
    const DartImageInfo &img,
    const size_t *site_indices,
    size_t count,
    uintptr_t page_start,
    size_t page_size,
    bool reverse,
    PatchWriteDiag *diag
) {
    if (count == 0) return true;

    bool any_needs_write = false;
    for (size_t k = 0; k < count; ++k) {
        const auto &site = img.active_sites[site_indices[k]];
        if (site.rva == 0 || (site.rva & 3U) != 0) return false;
        const uintptr_t addr = img.base + static_cast<uintptr_t>(site.rva);
        if (!range_has_flags(img, addr, sizeof(uint32_t), PF_R | PF_X)) return false;
        const uint32_t expected = reverse ? site.patch_word : site.expected_word;
        const uint32_t target = reverse ? site.expected_word : site.patch_word;
        const uint32_t cur = __atomic_load_n(reinterpret_cast<const uint32_t *>(addr), __ATOMIC_ACQUIRE);
        if (cur == target) continue;
        if (cur != expected) {
            if (diag != nullptr) diag->mode = "preimage_mismatch";
            return false;
        }
        any_needs_write = true;
    }

    if (!any_needs_write) {
        if (diag != nullptr) diag->mode = "already_set";
        return true;
    }

    // Android 17 SELinux invariant (verified on plat_sepolicy.cil + Linux 6.12 selinux_file_mprotect):
    // platform_app_36 has `allow appdomain self (process (execmem))` but NOT `FILE__EXECMOD` on
    // `apk_data_file`. Keeping PROT_EXEC continuously set via RX -> RWX -> RX ensures `!(vma->vm_flags & VM_EXEC)`
    // is always false, so FILE__EXECMOD is never triggered and concurrent Dart threads never fault.
    void *page_ptr = reinterpret_cast<void *>(page_start);
    if (mprotect(page_ptr, page_size, PROT_READ | PROT_WRITE | PROT_EXEC) != 0) {
        if (diag != nullptr) {
            diag->mode = "mprotect_rwx_failed";
            diag->last_errno = errno;
        }
        return false;
    }

    uintptr_t min_addr = UINTPTR_MAX;
    uintptr_t max_end = 0;
    for (size_t k = 0; k < count; ++k) {
        const auto &site = img.active_sites[site_indices[k]];
        const uintptr_t addr = img.base + static_cast<uintptr_t>(site.rva);
        const uint32_t target = reverse ? site.expected_word : site.patch_word;
        auto *insn_ptr = reinterpret_cast<uint32_t *>(addr);
        __atomic_store_n(insn_ptr, target, __ATOMIC_RELEASE);
        if (addr < min_addr) min_addr = addr;
        if (addr + sizeof(uint32_t) > max_end) max_end = addr + sizeof(uint32_t);
    }

    if (min_addr < max_end) {
        __builtin___clear_cache(
            reinterpret_cast<char *>(min_addr),
            reinterpret_cast<char *>(max_end)
        );
    }

    const int restore_rc = mprotect(page_ptr, page_size, PROT_READ | PROT_EXEC);
    const int restore_err = (restore_rc != 0) ? errno : 0;

    bool all_verified = true;
    for (size_t k = 0; k < count; ++k) {
        const auto &site = img.active_sites[site_indices[k]];
        const uintptr_t addr = img.base + static_cast<uintptr_t>(site.rva);
        const uint32_t target = reverse ? site.expected_word : site.patch_word;
        if (__atomic_load_n(reinterpret_cast<const uint32_t *>(addr), __ATOMIC_ACQUIRE) != target) {
            all_verified = false;
            break;
        }
    }

    if (diag != nullptr) {
        diag->mode = (restore_rc == 0) ? "rwx_rx_batch" : "rwx_kept";
        diag->last_errno = restore_err;
    }
    return all_verified;
}

bool verify_all_active_preimages(const DartImageInfo &img) {
    if (img.active_site_count == 0) return false;
    for (size_t i = 0; i < img.active_site_count; ++i) {
        const auto &site = img.active_sites[i];
        if (site.rva == 0 || (site.rva & 3U) != 0) return false;
        const uintptr_t addr = img.base + static_cast<uintptr_t>(site.rva);
        if (!range_has_flags(img, addr, sizeof(uint32_t), PF_R | PF_X)) return false;
        const uint32_t cur = __atomic_load_n(reinterpret_cast<const uint32_t *>(addr), __ATOMIC_ACQUIRE);
        if (cur != site.expected_word && cur != site.patch_word) return false;
    }
    return true;
}

bool all_active_sites_patched(const DartImageInfo &img) {
    if (img.active_site_count == 0) return false;
    for (size_t i = 0; i < img.active_site_count; ++i) {
        const auto &site = img.active_sites[i];
        if (site.rva == 0 || (site.rva & 3U) != 0) return false;
        const uintptr_t addr = img.base + static_cast<uintptr_t>(site.rva);
        if (!range_has_flags(img, addr, sizeof(uint32_t), PF_R | PF_X)) return false;
        const uint32_t cur = __atomic_load_n(reinterpret_cast<const uint32_t *>(addr), __ATOMIC_ACQUIRE);
        if (cur != site.patch_word) return false;
    }
    return true;
}

bool apply_all_active_sites(const DartImageInfo &img, bool reverse, PatchWriteDiag *diag) {
    if (img.active_site_count == 0) return false;

    const long ps_raw = sysconf(_SC_PAGESIZE);
    const size_t page_size = ps_raw > 0 ? static_cast<size_t>(ps_raw) : 4096U;
    const uintptr_t mask = ~(static_cast<uintptr_t>(page_size) - 1U);

    uintptr_t pages[kMaxPatchSites];
    size_t page_count = 0;
    for (size_t i = 0; i < img.active_site_count; ++i) {
        const uintptr_t p = (img.base + static_cast<uintptr_t>(img.active_sites[i].rva)) & mask;
        bool seen = false;
        for (size_t j = 0; j < page_count; ++j) {
            if (pages[j] == p) {
                seen = true;
                break;
            }
        }
        if (!seen) {
            pages[page_count++] = p;
        }
    }

    size_t applied_pages = 0;
    for (size_t p = 0; p < page_count; ++p) {
        size_t batch[kMaxPatchSites];
        size_t batch_count = 0;
        for (size_t i = 0; i < img.active_site_count; ++i) {
            const uintptr_t sp = (img.base + static_cast<uintptr_t>(img.active_sites[i].rva)) & mask;
            if (sp == pages[p]) {
                batch[batch_count++] = i;
            }
        }
        if (!patch_page_sites(img, batch, batch_count, pages[p], page_size, reverse, diag)) {
            PatchWriteDiag ignored {};
            while (applied_pages > 0) {
                --applied_pages;
                size_t rb[kMaxPatchSites];
                size_t rb_count = 0;
                for (size_t i = 0; i < img.active_site_count; ++i) {
                    const uintptr_t sp = (img.base + static_cast<uintptr_t>(img.active_sites[i].rva)) & mask;
                    if (sp == pages[applied_pages]) {
                        rb[rb_count++] = i;
                    }
                }
                patch_page_sites(img, rb, rb_count, pages[applied_pages], page_size, !reverse, &ignored);
            }
            return false;
        }
        applied_pages++;
    }
    return true;
}

void write_probe_log(
    const char *cache_dir,
    const char *cfg_source,
    const char *binder_status,
    int32_t binder_rc,
    const NativeHomeConfig &cfg,
    const FuseState &fuse,
    const DartImageInfo &img,
    const PatchWriteDiag &diag,
    const char *patch_status,
    bool push_wms_telemetry
) {
    const auto &loc = img.locate;
    const auto &dis = img.disable_locate;
    const unsigned long iso_instr_rva =
        static_cast<unsigned long>(img.iso_instr >= img.base ? img.iso_instr - img.base : 0);
    const int cfg_flags =
        ((cfg.module_enabled != 0) ? 1 : 0) |
        ((cfg.hide_recents_clear != 0) ? 2 : 0) |
        ((cfg.enable_zero_dex_patch != 0) ? 4 : 0);
    const char *sm_src = g_sm_resolve_source.load(std::memory_order_acquire);

    char report[3584];
    const int n = snprintf(
        report,
        sizeof(report),
        "timestamp=%lld\n"
        "pid=%d\n"
        "prog=%s\n"
        "api_version=%u\n"
        "tx_code=0x%08x\n"
        "spawner_hooked=%d\n"
        "sm_source=%s\n"
        "cfg_source=%s\n"
        "binder_status=%s\n"
        "binder_rc=%d\n"
        "cfg_flags=%d\n"
        "module_enabled=%d\n"
        "hide_recents_clear=%d\n"
        "enable_zero_dex_patch=%d\n"
        "safe_mode_fuse_enabled=%d\n"
        "remote_fuse_tripped=%d\n"
        "local_fuse_tripped=%d\n"
        "local_recent_crashes=%d\n"
        "cache_epoch=%d\n"
        "libapp_found=%d\n"
        "libapp_path=%s\n"
        "libapp_base=0x%lx\n"
        "instr_source=%s\n"
        "dynamic_sym_count=%u\n"
        "dart_build_id=%s\n"
        "iso_data_off=0x%lx\n"
        "iso_data_size=%zu\n"
        "iso_instr_off=0x%lx\n"
        "iso_instr_size=%zu\n"
        "anchor_normal_clear=%zu@0x%lx\n"
        "anchor_power_clear=%zu@0x%lx\n"
        "anchor_clear_anim=%zu@0x%lx\n"
        "anchor_clear_entry=%zu@0x%lx\n"
        "anchor_clear_asset=%zu@0x%lx\n"
        "dart_prologues=%u\n"
        "pp_pool_loads=%u\n"
        "sync_candidates=%u\n"
        "init_candidates=%u\n"
        "hide_candidates=%u\n"
        "disable_candidates=%u\n"
        "disable_overlay_calls=%zu\n"
        "active_site_count=%zu\n"
        "sync_rva=0x%llx\n"
        "init_rva=0x%llx\n"
        "show_fn_rva=0x%llx\n"
        "hide_fn_rva=0x%llx\n"
        "fold_fn_rva=0x%llx\n"
        "overlay_fn_rva=0x%llx\n"
        "fields=a:%d,b:%d,ctrl:%d\n"
        "site1=0x%llx:%08x->%08x\n"
        "site2=0x%llx:%08x->%08x\n"
        "site3=0x%llx:%08x->%08x\n"
        "patch_mode=%s\n"
        "patch_errno=%d\n"
        "patch_status=%s\n"
        "madvise_guard=%d\n"
        "madvise_pages=%zu\n"
        "madvise_hits=%llu\n",
        static_cast<long long>(now_epoch_sec()),
        static_cast<int>(getpid()),
        getprogname() ? getprogname() : "null",
        g_api_version,
        kTxCodeNativeCfg,
        g_spawner_hooked.load(std::memory_order_relaxed) ? 1 : 0,
        sm_src ? sm_src : "none",
        cfg_source,
        binder_status,
        binder_rc,
        cfg_flags,
        cfg.module_enabled,
        cfg.hide_recents_clear,
        cfg.enable_zero_dex_patch,
        cfg.safe_mode_fuse_enabled,
        cfg.remote_fuse_tripped,
        fuse.tripped,
        fuse.recent_crashes,
        cfg.cache_epoch,
        img.found ? 1 : 0,
        img.path,
        static_cast<unsigned long>(img.base),
        img.instr_source,
        img.dynamic_sym_count,
        img.build_id,
        static_cast<unsigned long>(img.iso_data >= img.base ? img.iso_data - img.base : 0),
        img.iso_data_size,
        iso_instr_rva,
        img.iso_instr_size,
        img.normal_clear_hits,
        static_cast<unsigned long>(img.normal_clear_first_off),
        img.power_clear_hits,
        static_cast<unsigned long>(img.power_clear_first_off),
        img.clear_anim_hits,
        static_cast<unsigned long>(img.clear_anim_first_off),
        img.clear_entry_hits,
        static_cast<unsigned long>(img.clear_entry_first_off),
        img.clear_asset_hits,
        static_cast<unsigned long>(img.clear_asset_first_off),
        loc.dart_prologues,
        loc.pp_pool_loads,
        loc.sync_candidates,
        loc.init_candidates,
        loc.patch_candidates,
        dis.patch_candidates,
        dis.overlay_call_count,
        img.active_site_count,
        static_cast<unsigned long long>(loc.sync_rva),
        static_cast<unsigned long long>(loc.init_rva),
        static_cast<unsigned long long>(loc.show_fn_rva),
        static_cast<unsigned long long>(loc.hide_fn_rva),
        static_cast<unsigned long long>(dis.fold_fn_rva),
        static_cast<unsigned long long>(dis.overlay_fn_rva),
        loc.field_a_off,
        loc.field_b_off,
        loc.controller_field_off,
        static_cast<unsigned long long>(loc.site1_early_return.rva),
        loc.site1_early_return.expected_word,
        loc.site1_early_return.patch_word,
        static_cast<unsigned long long>(loc.site2_branch_hide.rva),
        loc.site2_branch_hide.expected_word,
        loc.site2_branch_hide.patch_word,
        static_cast<unsigned long long>(loc.site3_init_call.rva),
        loc.site3_init_call.expected_word,
        loc.site3_init_call.patch_word,
        diag.mode,
        diag.last_errno,
        patch_status,
        g_madvise_guard_armed.load(std::memory_order_relaxed) ? 1 : 0,
        g_protected_page_count.load(std::memory_order_relaxed),
        static_cast<unsigned long long>(g_madvise_guard_hits.load(std::memory_order_relaxed))
    );

    char telemetry[640];
    snprintf(
        telemetry,
        sizeof(telemetry),
        "pid=%d so=%s src=%s dyn=%u iso=0x%lx rx_sz=%zu sm=%s hide=%d(%u) dis=%d(%u,calls=%zu) "
        "sites=%zu cfg=%s(%s:%d) flags=%d status=%s mode=%s errno=%d "
        "sync=0x%llx init=0x%llx ov=0x%llx fold=0x%llx madv=%d/%zu/%llu",
        static_cast<int>(getpid()),
        path_basename(img.path),
        img.instr_source,
        img.dynamic_sym_count,
        iso_instr_rva,
        img.iso_instr_size,
        sm_src ? sm_src : "none",
        img.has_hide_clear ? 1 : 0,
        loc.patch_candidates,
        img.has_disable_clear ? 1 : 0,
        dis.patch_candidates,
        dis.overlay_call_count,
        img.active_site_count,
        cfg_source,
        binder_status,
        binder_rc,
        cfg_flags,
        patch_status,
        diag.mode,
        diag.last_errno,
        static_cast<unsigned long long>(loc.sync_rva),
        static_cast<unsigned long long>(loc.init_rva),
        static_cast<unsigned long long>(dis.overlay_fn_rva),
        static_cast<unsigned long long>(dis.fold_fn_rva),
        g_madvise_guard_armed.load(std::memory_order_relaxed) ? 1 : 0,
        g_protected_page_count.load(std::memory_order_relaxed),
        static_cast<unsigned long long>(g_madvise_guard_hits.load(std::memory_order_relaxed))
    );

    LOGI("event=native_recents_clear %s", telemetry);

    if (push_wms_telemetry) {
        report_status_via_wms_binder(telemetry);
    }

    if (cache_dir != nullptr && cache_dir[0] != '\0' && n > 0) {
        char path[320];
        snprintf(path, sizeof(path), "%s/hypergo_native_probe.log", cache_dir);
        write_file_atomic(path, report, static_cast<size_t>(n));
    }
}

void wake_home_watcher() {
    g_wake_epoch.fetch_add(1, std::memory_order_release);
    g_wake_cv.notify_all();
}

void home_watcher_loop() {
    pthread_setname_np(pthread_self(), "hypergo-home");
    LOGI("event=native_watcher_started pid=%d tx=0x%08x", static_cast<int>(getpid()), kTxCodeNativeCfg);

    // Phase 1: Wait until Flutter maps libapp.so (woken immediately by on_library_loaded or 150ms poll).
    DartImageInfo img {};
    for (int attempt = 0; !img.found; ++attempt) {
        void *dl_handle = g_libapp_dl_handle.load(std::memory_order_acquire);
        PhdrSearchContext search_ctx {};
        search_ctx.out = &img;
        if (dl_handle != nullptr) {
            const void *iso_sym = dlsym(dl_handle, "_kDartIsolateSnapshotInstructions");
            search_ctx.target_symbol_addr = reinterpret_cast<uintptr_t>(iso_sym);
        }
        dl_iterate_phdr(phdr_find_home_libapp, &search_ctx);
        if (img.found) break;

        const uint64_t seen = g_wake_epoch.load(std::memory_order_acquire);
        const int wait_ms = (attempt < kLibappFastPollAttempts) ? kLibappFastPollMs : kLibappSlowPollMs;
        std::unique_lock<std::mutex> lock(g_wake_mutex);
        g_wake_cv.wait_for(lock, std::chrono::milliseconds(wait_ms), [seen]() {
            return g_wake_epoch.load(std::memory_order_acquire) != seen;
        });
    }

    inspect_dart_aot_image(&img);

    char cache_dir[256] = {0};
    const bool has_cache_dir = resolve_cache_dir(cache_dir, sizeof(cache_dir));

    // Evaluate 30-second double-crash fuse ONCE per launcher startup.
    FuseState fuse {};
    if (has_cache_dir) {
        load_fuse_state(cache_dir, &fuse);
    }
    const int64_t boot_now_sec = now_epoch_sec();
    const bool same_build = (fuse.build_id[0] != '\0' && strcmp(fuse.build_id, img.build_id) == 0);
    if (!same_build && img.build_id[0] != '\0') {
        fuse.recent_crashes = 0;
        fuse.tripped = 0;
        fuse.last_arm_sec = 0;
        snprintf(fuse.build_id, sizeof(fuse.build_id), "%s", img.build_id);
    }
    bool startup_crash_incremented = false;
    if (fuse.last_arm_sec > 0 &&
        boot_now_sec > 0 &&
        (boot_now_sec - fuse.last_arm_sec) <= kFuseWindowSec) {
        fuse.recent_crashes++;
        startup_crash_incremented = true;
        if (fuse.recent_crashes >= kFuseTripThreshold) {
            fuse.tripped = 1;
        }
        if (has_cache_dir) {
            save_fuse_state(cache_dir, fuse);
        }
    }

    bool remote_trip_reported = false;
    bool fuse_arm_recorded = false;
    bool fuse_cleared_after_stable = false;
    int64_t first_arm_epoch = 0;
    bool is_patched = false;
    bool wms_ever_succeeded = false;
    bool logged_once = false;

    NativeHomeConfig last_cfg {};
    bool has_last_cfg = false;
    const char *last_status = "";
    const char *last_binder_err = "";
    int poll_ms = kConfigPollMinMs;

    // Phase 2: Live WMS Binder sync, dynamic arm/rollback, and page-reclaim self-healing.
    for (;;) {
        NativeHomeConfig cfg {};
        const char *cfg_source = "default";
        const char *binder_err = "not_attempted";
        int32_t binder_rc = 0;

        if (query_config_via_wms_binder(kFuseOpQuery, &cfg, &binder_err, &binder_rc)) {
            cfg_source = "wms_binder";
            wms_ever_succeeded = true;
            if (has_cache_dir &&
                (!has_last_cfg || memcmp(&cfg, &last_cfg, offsetof(NativeHomeConfig, crc32)) != 0)) {
                save_cached_config(cache_dir, cfg);
            }
            if (startup_crash_incremented && fuse.tripped != 0 && !remote_trip_reported) {
                const char *trip_err = nullptr;
                int32_t trip_rc = 0;
                NativeHomeConfig ignored {};
                if (query_config_via_wms_binder(kFuseOpMarkTripped, &ignored, &trip_err, &trip_rc)) {
                    remote_trip_reported = true;
                }
            }
        } else if (has_last_cfg) {
            cfg = last_cfg;
            cfg_source = "in_memory_cache";
        } else if (has_cache_dir && load_cached_config(cache_dir, &cfg)) {
            cfg_source = "disk_cache";
        }

        const bool patch_requested =
            cfg.module_enabled != 0 &&
            cfg.hide_recents_clear != 0 &&
            cfg.enable_zero_dex_patch != 0;
        const bool fuse_tripped =
            cfg.safe_mode_fuse_enabled != 0 &&
            (fuse.tripped != 0 || cfg.remote_fuse_tripped != 0);

        const char *patch_status = "stock_disabled";
        PatchWriteDiag diag {};

        if (!patch_requested) {
            if (is_patched) {
                if (apply_all_active_sites(img, true, &diag)) {
                    is_patched = false;
                    patch_status = "restored_stock";
                } else {
                    patch_status = "rollback_failed";
                }
            } else {
                patch_status = "stock_disabled";
            }
        } else if (fuse_tripped) {
            if (is_patched) {
                apply_all_active_sites(img, true, &diag);
                is_patched = false;
            }
            patch_status = "declined_fuse_tripped";
        } else if (img.active_site_count == 0) {
            patch_status = "declined_not_unique";
        } else if (is_patched) {
            // Self-heal if kernel page reclaim reverted any code page before madvise guard attached.
            if (all_active_sites_patched(img)) {
                patch_status = "armed";
                diag.mode = "verified_live";
            } else if (apply_all_active_sites(img, false, &diag)) {
                patch_status = "rearmed_after_reclaim";
            } else {
                is_patched = false;
                patch_status = "declined_rearm_failed";
            }
        } else if (!verify_all_active_preimages(img)) {
            patch_status = "declined_preimage_mismatch";
        } else {
            for (size_t s = 0; s < img.active_site_count; ++s) {
                register_protected_page(img.base + static_cast<uintptr_t>(img.active_sites[s].rva));
            }
            install_madvise_guard();

            if (!fuse_arm_recorded) {
                first_arm_epoch = now_epoch_sec();
                fuse.last_arm_sec = first_arm_epoch;
                fuse_arm_recorded = true;
                if (has_cache_dir) {
                    save_fuse_state(cache_dir, fuse);
                }
            }

            if (apply_all_active_sites(img, false, &diag)) {
                is_patched = true;
                patch_status = "armed";
            } else {
                patch_status = "mprotect_fail";
            }
        }

        // Clear local crash sentinel once launcher has survived stably past 32s after arming.
        if (is_patched && fuse_arm_recorded && !fuse_cleared_after_stable && first_arm_epoch > 0) {
            const int64_t elapsed = now_epoch_sec() - first_arm_epoch;
            if (elapsed >= (kFuseWindowSec + 2)) {
                fuse_cleared_after_stable = true;
                fuse.last_arm_sec = 0;
                fuse.recent_crashes = 0;
                fuse.tripped = 0;
                if (has_cache_dir) {
                    save_fuse_state(cache_dir, fuse);
                }
            }
        }

        const bool cfg_changed =
            !has_last_cfg ||
            cfg.module_enabled != last_cfg.module_enabled ||
            cfg.hide_recents_clear != last_cfg.hide_recents_clear ||
            cfg.enable_zero_dex_patch != last_cfg.enable_zero_dex_patch ||
            cfg.remote_fuse_tripped != last_cfg.remote_fuse_tripped;
        const bool status_changed =
            !logged_once ||
            strcmp(patch_status, last_status) != 0 ||
            strcmp(binder_err, last_binder_err) != 0 ||
            cfg_changed;

        if (status_changed) {
            write_probe_log(
                has_cache_dir ? cache_dir : nullptr,
                cfg_source,
                binder_err,
                binder_rc,
                cfg,
                fuse,
                img,
                diag,
                patch_status,
                wms_ever_succeeded
            );
            logged_once = true;
            last_status = patch_status;
            last_binder_err = binder_err;
        }

        if (wms_ever_succeeded || strcmp(cfg_source, "disk_cache") == 0) {
            last_cfg = cfg;
            has_last_cfg = true;
        }

        // Back off while nothing changes: every iteration is a Binder call into system_server.
        int sleep_ms;
        if (!wms_ever_succeeded) {
            sleep_ms = 500;
        } else if (status_changed) {
            poll_ms = kConfigPollMinMs;
            sleep_ms = poll_ms;
        } else {
            const int cap = is_patched ? kConfigPollArmedMaxMs : kConfigPollIdleMaxMs;
            poll_ms = (poll_ms >= cap / 2) ? cap : poll_ms * 2;
            sleep_ms = poll_ms;
        }
        const uint64_t seen = g_wake_epoch.load(std::memory_order_acquire);
        std::unique_lock<std::mutex> lock(g_wake_mutex);
        const bool woken = g_wake_cv.wait_for(lock, std::chrono::milliseconds(sleep_ms), [seen]() {
            return g_wake_epoch.load(std::memory_order_acquire) != seen;
        });
        if (woken) {
            poll_ms = kConfigPollMinMs;
        }
    }
}

void *home_watcher_thread_entry(void *arg) {
    (void)arg;
    home_watcher_loop();
    return nullptr;
}

void ensure_home_watcher_started() {
    if (!is_miui_home_process()) return;
    const pid_t pid = getpid();
    pid_t expected = g_watcher_pid.load(std::memory_order_acquire);
    if (expected == pid) {
        wake_home_watcher();
        return;
    }
    while (expected != pid) {
        if (g_watcher_pid.compare_exchange_weak(
                expected, pid, std::memory_order_acq_rel, std::memory_order_relaxed)) {
            pthread_t tid {};
            if (pthread_create(&tid, nullptr, home_watcher_thread_entry, nullptr) == 0) {
                pthread_detach(tid);
            } else {
                g_watcher_pid.store(0, std::memory_order_release);
                LOGE("event=native_watcher_spawn_failed errno=%d", errno);
            }
            return;
        }
    }
    wake_home_watcher();
}

void hook_setprogname(const char *name) {
    if (g_orig_setprogname != nullptr) {
        g_orig_setprogname(name);
    }
    if (name == nullptr) return;
    const pid_t pid = getpid();
    if (strcmp(name, kTargetPkg) == 0) {
        g_home_pid.store(pid, std::memory_order_release);
        g_ignored_pid.store(0, std::memory_order_release);
        LOGI("event=native_specialize_detected process=%s pid=%d", name, static_cast<int>(pid));
        ensure_home_watcher_started();
    } else if (!is_spawner_token(name)) {
        g_ignored_pid.store(pid, std::memory_order_release);
    }
}

void on_library_loaded(const char *name, void *handle) {
    if (name == nullptr) return;
    if (!is_miui_home_process()) return;
    if (is_libapp_soname_or_path(name) && handle != nullptr) {
        g_libapp_dl_handle.store(handle, std::memory_order_release);
    }
    // Start watcher on the first library loaded in com.miui.home (even if setprogname was bypassed)
    // and wake immediately if libapp.so just finished loading.
    if (g_watcher_pid.load(std::memory_order_acquire) != getpid() || is_libapp_soname_or_path(name)) {
        ensure_home_watcher_started();
    }
}

} // namespace

extern "C" [[gnu::visibility("default")]] [[gnu::used]]
NativeOnModuleLoaded native_init(const NativeAPIEntries *entries) {
    if (entries == nullptr || entries->hook_func == nullptr) {
        LOGE("event=native_init result=fail code=LSM-NATIVE-006 reason=invalid_entries");
        return nullptr;
    }

    char exe_buf[128] = {0};
    char cmd_buf[128] = {0};
    read_proc_exe(exe_buf, sizeof(exe_buf));
    read_proc_cmdline(cmd_buf, sizeof(cmd_buf));

    const bool is_home_now = is_miui_home_process();
    const bool is_spawner = !is_home_now && is_hyos_spawner_process(exe_buf, cmd_buf);

    // Zero overhead & zero intrusion on every non-target process.
    if (!is_home_now && !is_spawner) {
        return nullptr;
    }

    g_api_version = entries->version;
    g_hook_func = entries->hook_func;
    g_unhook_func = entries->unhook_func;

    const char *prog = getprogname();
    LOGI(
        "event=native_init result=ok version=%u pid=%d exe=%s cmd=%s prog=%s spawner=%d home=%d tx=0x%08x",
        entries->version,
        static_cast<int>(getpid()),
        exe_buf[0] ? exe_buf : "unknown",
        cmd_buf[0] ? cmd_buf : "unknown",
        prog ? prog : "null",
        is_spawner ? 1 : 0,
        is_home_now ? 1 : 0,
        kTxCodeNativeCfg
    );

    if (is_home_now) {
        ensure_home_watcher_started();
    } else if (is_spawner) {
        const char *sp_src = nullptr;
        void *sym = resolve_symbol_in_loaded_so("libc.so", "setprogname", &sp_src);
        void *backup = nullptr;
        if (sym != nullptr &&
            g_hook_func(sym, reinterpret_cast<void *>(hook_setprogname), &backup) == 0 &&
            backup != nullptr) {
            g_orig_setprogname = reinterpret_cast<SetProgNameFn>(backup);
            g_spawner_hooked.store(true, std::memory_order_release);
            LOGI("event=native_spawner_hook result=ok target=setprogname src=%s", sp_src ? sp_src : "none");
        } else {
            LOGW("event=native_spawner_hook result=fail code=LSM-NATIVE-005 target=setprogname");
        }
    }

    return on_library_loaded;
}
