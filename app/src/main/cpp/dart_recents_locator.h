#ifndef HYPERGO_DART_RECENTS_LOCATOR_H
#define HYPERGO_DART_RECENTS_LOCATOR_H

#include <stddef.h>
#include <stdint.h>
#include <string.h>

namespace hypergo {

constexpr uint32_t kElfPfX = 1U;
constexpr uint32_t kElfPfW = 2U;
constexpr uint32_t kElfPfR = 4U;

struct ElfSegment {
    uintptr_t start = 0;
    uintptr_t end = 0;
    uint32_t flags = 0;
};

struct DartElfSymbols {
    bool parsed_dynamic = false;
    uint32_t sym_count = 0;
    uintptr_t build_id_va = 0;
    size_t build_id_size = 0;
    uintptr_t vm_data_va = 0;
    uintptr_t iso_data_va = 0;
    size_t iso_data_size = 0;
    uintptr_t vm_instr_va = 0;
    uintptr_t iso_instr_va = 0;
    size_t iso_instr_size = 0;
};

struct RecentsClearPatchSite {
    uint64_t rva = 0;
    uint32_t expected_word = 0;
    uint32_t patch_word = 0;
};

constexpr size_t kMaxDisableClearCallSites = 16;

struct RecentsClearLocateResult {
    uint32_t dart_prologues = 0;
    uint32_t pp_pool_loads = 0;
    uint32_t sync_candidates = 0;
    uint32_t init_candidates = 0;
    uint32_t patch_candidates = 0;

    uint64_t sync_rva = 0;
    uint64_t init_rva = 0;
    uint64_t show_fn_rva = 0;
    uint64_t hide_fn_rva = 0;
    int32_t field_a_off = 0;
    int32_t field_b_off = 0;
    int32_t controller_field_off = 0;

    RecentsClearPatchSite site1_early_return{};
    RecentsClearPatchSite site2_branch_hide{};
    RecentsClearPatchSite site3_init_call{};
};

struct RecentsDisableClearLocateResult {
    uint32_t fold_candidates = 0;
    uint32_t overlay_candidates = 0;
    uint32_t patch_candidates = 0;

    uint64_t fold_fn_rva = 0;
    uint64_t helper_fn_rva = 0;
    uint64_t overlay_fn_rva = 0;
    uint32_t empty_widget_insn = 0;

    size_t overlay_call_count = 0;
    RecentsClearPatchSite overlay_call_sites[kMaxDisableClearCallSites];
    RecentsClearPatchSite fold_early_ret_sites[4];
};

namespace detail {

struct PortableElf64Dyn {
    int64_t d_tag;
    uint64_t d_val;
};

struct PortableElf64Sym {
    uint32_t st_name;
    uint8_t st_info;
    uint8_t st_other;
    uint16_t st_shndx;
    uint64_t st_value;
    uint64_t st_size;
};

constexpr int64_t kDtNull = 0;
constexpr int64_t kDtHash = 4;
constexpr int64_t kDtStrtab = 5;
constexpr int64_t kDtSymtab = 6;
constexpr int64_t kDtStrsz = 10;
constexpr int64_t kDtSyment = 11;
constexpr int64_t kDtGnuHash = 0x6FFFFEF5LL;

inline bool elf_range_has_flags(
    const ElfSegment *segments,
    size_t segment_count,
    uintptr_t addr,
    size_t len,
    uint32_t req_flags
) {
    if (segments == nullptr || addr == 0 || len == 0 || addr > UINTPTR_MAX - len) {
        return false;
    }
    const uintptr_t end = addr + len;
    for (size_t i = 0; i < segment_count; ++i) {
        if ((segments[i].flags & req_flags) == req_flags &&
            addr >= segments[i].start &&
            end <= segments[i].end) {
            return true;
        }
    }
    return false;
}

inline size_t elf_segment_remaining(
    const ElfSegment *segments,
    size_t segment_count,
    uintptr_t addr,
    uint32_t req_flags
) {
    if (segments == nullptr || addr == 0) return 0;
    for (size_t i = 0; i < segment_count; ++i) {
        if ((segments[i].flags & req_flags) == req_flags &&
            addr >= segments[i].start &&
            addr < segments[i].end) {
            return segments[i].end - addr;
        }
    }
    return 0;
}

/**
 * Safely resolves an in-memory PT_DYNAMIC pointer (`d_un.d_ptr`).
 * Handles BOTH relocated absolute pointers (already within a readable PT_LOAD segment)
 * and unrelocated ELF relative virtual addresses (`base + raw_val`).
 */
inline uintptr_t resolve_dynamic_ptr(
    uintptr_t base,
    const ElfSegment *segments,
    size_t segment_count,
    uint64_t raw_val,
    size_t min_bytes
) {
    if (raw_val == 0) return 0;
    const uintptr_t direct = static_cast<uintptr_t>(raw_val);
    if (elf_range_has_flags(segments, segment_count, direct, min_bytes, kElfPfR)) {
        return direct;
    }
    if (raw_val <= static_cast<uint64_t>(UINTPTR_MAX - base)) {
        const uintptr_t relocated = base + direct;
        if (elf_range_has_flags(segments, segment_count, relocated, min_bytes, kElfPfR)) {
            return relocated;
        }
    }
    return 0;
}

inline uint32_t parse_gnu_hash_sym_count(
    const ElfSegment *segments,
    size_t segment_count,
    uintptr_t gnu_hash_va
) {
    if (!elf_range_has_flags(segments, segment_count, gnu_hash_va, 16, kElfPfR)) {
        return 0;
    }
    const auto *hdr = reinterpret_cast<const uint32_t *>(gnu_hash_va);
    const uint32_t nbuckets = hdr[0];
    const uint32_t symoffset = hdr[1];
    const uint32_t bloom_size = hdr[2];
    if (nbuckets == 0 || nbuckets > 65536U || bloom_size > 65536U) {
        return 0;
    }

    const size_t bloom_bytes = static_cast<size_t>(bloom_size) * sizeof(uint64_t);
    const size_t buckets_bytes = static_cast<size_t>(nbuckets) * sizeof(uint32_t);
    const uintptr_t buckets_va = gnu_hash_va + 16U + bloom_bytes;
    if (!elf_range_has_flags(segments, segment_count, buckets_va, buckets_bytes, kElfPfR)) {
        return 0;
    }

    const auto *buckets = reinterpret_cast<const uint32_t *>(buckets_va);
    uint32_t max_idx = 0;
    for (uint32_t i = 0; i < nbuckets; ++i) {
        if (buckets[i] > max_idx) {
            max_idx = buckets[i];
        }
    }
    if (max_idx < symoffset) {
        return symoffset;
    }

    const uintptr_t chains_va = buckets_va + buckets_bytes;
    uint32_t idx = max_idx;
    for (uint32_t steps = 0; steps < 65536U; ++steps) {
        const uintptr_t entry_va = chains_va + static_cast<size_t>(idx - symoffset) * sizeof(uint32_t);
        if (!elf_range_has_flags(segments, segment_count, entry_va, sizeof(uint32_t), kElfPfR)) {
            return 0;
        }
        const uint32_t chain_val = *reinterpret_cast<const uint32_t *>(entry_va);
        if ((chain_val & 1U) != 0U) {
            return idx + 1U;
        }
        idx++;
    }
    return 0;
}

inline bool safe_cstr_equals(
    const ElfSegment *segments,
    size_t segment_count,
    uintptr_t str_va,
    size_t max_len,
    const char *expected
) {
    const size_t exp_len = strlen(expected);
    if (exp_len + 1U > max_len) return false;
    if (!elf_range_has_flags(segments, segment_count, str_va, exp_len + 1U, kElfPfR)) {
        return false;
    }
    const auto *s = reinterpret_cast<const char *>(str_va);
    return memcmp(s, expected, exp_len + 1U) == 0;
}

// Verified Dart AOT ARM64 ABI constants on HyperOS 4 com.miui.home libapp.so:
//   X15 = Dart stack pointer (SP)
//   X22 = Dart Object::null() (true = X22+0x20 [bit4=0], false = X22+0x30 [bit4=1])
//   X27 = Dart Object Pool (PP)
//   X28 = Dart Compressed Heap Base (decompressed via add xD, xD, x28, lsl #32)
constexpr uint32_t kDartStpFpLr   = 0xA9BF79FDU; // stp x29, x30, [x15, #-0x10]!
constexpr uint32_t kDartMovFpSp   = 0xAA0F03FDU; // mov x29, x15
constexpr uint32_t kDartRetNull   = 0xAA1603E0U; // mov x0, x22
constexpr uint32_t kDartRestoreSp = 0xAA1D03EFU; // mov x15, x29
constexpr uint32_t kDartLdpFpLr   = 0xA8C179FDU; // ldp x29, x30, [x15], #0x10
constexpr uint32_t kArm64Ret      = 0xD65F03C0U; // ret
constexpr uint32_t kArm64Nop      = 0xD503201FU; // nop
constexpr uint32_t kDartHeapX0    = 0x8B1C8000U; // add x0, x0, x28, lsl #32
constexpr uint32_t kDartHeapX1    = 0x8B1C8021U; // add x1, x1, x28, lsl #32
constexpr uint32_t kDartHeapX3    = 0x8B1C8063U; // add x3, x3, x28, lsl #32
constexpr uint32_t kCmpW2W0       = 0x6B00005FU; // cmp w2, w0
constexpr uint32_t kCmpW0W16      = 0x6B10001FU; // cmp w0, w16
constexpr uint32_t kCmpW0W22      = 0x6B16001FU; // cmp w0, w22
constexpr uint32_t kCmpW2W22      = 0x6B16005FU; // cmp w2, w22
constexpr uint32_t kCmpW3W22      = 0x6B16007FU; // cmp w3, w22
constexpr uint32_t kMovX0X1       = 0xAA0103E0U; // mov x0, x1
constexpr uint32_t kMovX0X2       = 0xAA0203E0U; // mov x0, x2
constexpr uint32_t kMovX1X0       = 0xAA0003E1U; // mov x1, x0
constexpr uint32_t kMovX1X2       = 0xAA0203E1U; // mov x1, x2
constexpr uint32_t kDartTrueX0    = 0x910082C0U; // add x0, x22, #0x20
constexpr uint32_t kDartFalseX0   = 0x9100C2C0U; // add x0, x22, #0x30
constexpr uint32_t kDartTrueX1    = 0x910082C1U; // add x1, x22, #0x20

inline int32_t sign_extend(uint32_t val, int bits) {
    const uint32_t shift = static_cast<uint32_t>(32 - bits);
    return static_cast<int32_t>(val << shift) >> shift;
}

inline int32_t decode_ldur_stur_simm9(uint32_t w) {
    return sign_extend((w >> 12) & 0x1FFU, 9);
}

inline bool is_valid_dart_tagged_field(int32_t off) {
    // Dart compressed heap pointers are tagged with bit 0 = 1, so unscaled
    // LDUR/STUR offsets into Dart Instance fields are positive (4k - 1).
    return off >= 3 && off <= 255 && ((off + 1) & 3) == 0;
}

inline bool is_valid_negative_local(int32_t off, int32_t frame_bytes) {
    return off < 0 && off >= -frame_bytes && (off & 7) == 0;
}

inline bool is_dart_epilogue_3(const uint32_t *insns, size_t idx) {
    return insns[idx + 0] == kDartRestoreSp &&
           insns[idx + 1] == kDartLdpFpLr &&
           insns[idx + 2] == kArm64Ret;
}

inline bool is_dart_void_epilogue(const uint32_t *insns, size_t idx) {
    return insns[idx + 0] == kDartRetNull &&
           is_dart_epilogue_3(insns, idx + 1);
}

inline bool is_dart_prologue_at(const uint32_t *insns, size_t word_count, int64_t idx) {
    if (idx < 0 || static_cast<size_t>(idx) + 2 > word_count) {
        return false;
    }
    const size_t u = static_cast<size_t>(idx);
    return insns[u] == kDartStpFpLr && insns[u + 1] == kDartMovFpSp;
}

inline bool decode_b_cond_target(uint32_t w, uint32_t expected_cond, size_t idx, int64_t *out_target) {
    if ((w & 0xFF00001FU) != (0x54000000U | (expected_cond & 0xFU))) {
        return false;
    }
    const int32_t imm19 = sign_extend((w >> 5) & 0x7FFFFU, 19);
    *out_target = static_cast<int64_t>(idx) + static_cast<int64_t>(imm19);
    return true;
}

inline bool decode_tbz_tbnz_bit4_target(uint32_t w, bool is_nz, uint32_t rt, size_t idx, int64_t *out_target) {
    const uint32_t base_op = is_nz ? 0x37200000U : 0x36200000U;
    if ((w & 0xFFF8001FU) != (base_op | (rt & 0x1FU))) {
        return false;
    }
    const int32_t imm14 = sign_extend((w >> 5) & 0x3FFFU, 14);
    *out_target = static_cast<int64_t>(idx) + static_cast<int64_t>(imm14);
    return true;
}

inline bool decode_tbnz_w2_bit4_target(uint32_t w, size_t idx, int64_t *out_target) {
    return decode_tbz_tbnz_bit4_target(w, true, 2U, idx, out_target);
}

inline bool decode_b_or_bl_target(uint32_t w, bool is_link, size_t idx, int64_t *out_target) {
    const uint32_t op = is_link ? 0x94000000U : 0x14000000U;
    if ((w & 0xFC000000U) != op) {
        return false;
    }
    const int32_t imm26 = sign_extend(w & 0x03FFFFFFU, 26);
    *out_target = static_cast<int64_t>(idx) + static_cast<int64_t>(imm26);
    return true;
}

inline bool decode_any_pc_branch_target(uint32_t w, size_t idx, int64_t *out_target) {
    // B / BL: 0x14000000 / 0x94000000
    if ((w & 0x7C000000U) == 0x14000000U) {
        const int32_t imm26 = sign_extend(w & 0x03FFFFFFU, 26);
        *out_target = static_cast<int64_t>(idx) + static_cast<int64_t>(imm26);
        return true;
    }
    // B.cond: 0x54000000 (bit 4 == 0)
    if ((w & 0xFF000010U) == 0x54000000U) {
        const int32_t imm19 = sign_extend((w >> 5) & 0x7FFFFU, 19);
        *out_target = static_cast<int64_t>(idx) + static_cast<int64_t>(imm19);
        return true;
    }
    // CBZ / CBNZ: 0x34000000 / 0x35000000 / 0xB4000000 / 0xB5000000
    if ((w & 0x7E000000U) == 0x34000000U) {
        const int32_t imm19 = sign_extend((w >> 5) & 0x7FFFFU, 19);
        *out_target = static_cast<int64_t>(idx) + static_cast<int64_t>(imm19);
        return true;
    }
    // TBZ / TBNZ: 0x36000000 / 0x37000000 / 0xB6000000 / 0xB7000000
    if ((w & 0x7E000000U) == 0x36000000U) {
        const int32_t imm14 = sign_extend((w >> 5) & 0x3FFFU, 14);
        *out_target = static_cast<int64_t>(idx) + static_cast<int64_t>(imm14);
        return true;
    }
    return false;
}

inline bool is_dead_x0_overwrite(uint32_t w) {
    // ldur x0, [x29, #simm9]
    if ((w & 0xFFE00FFFU) == 0xF84003A0U) return true;
    // mov x0, x22 (Dart null return)
    if (w == kDartRetNull) return true;
    // ldr x0, [x27, #imm] (Dart pool constant load into x0)
    if ((w & 0xFFC003FFU) == 0xF9400360U) return true;
    return false;
}

inline bool encode_b_or_bl(bool is_link, int64_t word_delta, uint32_t *out_word) {
    constexpr int64_t kMinImm26 = -(int64_t{1} << 25);
    constexpr int64_t kMaxImm26 = (int64_t{1} << 25) - 1;
    if (word_delta < kMinImm26 || word_delta > kMaxImm26) {
        return false;
    }
    const uint32_t op = is_link ? 0x94000000U : 0x14000000U;
    *out_word = op | (static_cast<uint32_t>(word_delta) & 0x03FFFFFFU);
    return true;
}

} // namespace detail

/**
 * Pure dlopen-free in-memory ELF PT_DYNAMIC symbol resolver for Dart AOT libapp.so.
 * Works across Android Bionic linker namespaces without calling dlopen() or dlsym().
 */
inline bool resolve_dart_symbols_from_dynamic(
    uintptr_t base,
    const ElfSegment *segments,
    size_t segment_count,
    uintptr_t dynamic_va,
    size_t dynamic_size,
    DartElfSymbols *out
) {
    if (out == nullptr) return false;
    *out = DartElfSymbols{};
    if (segments == nullptr || segment_count == 0 || dynamic_va == 0 ||
        dynamic_size < sizeof(detail::PortableElf64Dyn)) {
        return false;
    }
    if (!detail::elf_range_has_flags(segments, segment_count, dynamic_va, dynamic_size, kElfPfR)) {
        return false;
    }

    uint64_t raw_symtab = 0;
    uint64_t raw_strtab = 0;
    uint64_t raw_hash = 0;
    uint64_t raw_gnu_hash = 0;
    size_t strsz = 0;
    size_t syment = sizeof(detail::PortableElf64Sym);

    const size_t max_dyn = dynamic_size / sizeof(detail::PortableElf64Dyn);
    const auto *dyn = reinterpret_cast<const detail::PortableElf64Dyn *>(dynamic_va);
    for (size_t i = 0; i < max_dyn; ++i) {
        if (dyn[i].d_tag == detail::kDtNull) break;
        switch (dyn[i].d_tag) {
            case detail::kDtSymtab:  raw_symtab = dyn[i].d_val; break;
            case detail::kDtStrtab:  raw_strtab = dyn[i].d_val; break;
            case detail::kDtStrsz:   strsz = static_cast<size_t>(dyn[i].d_val); break;
            case detail::kDtSyment:  syment = static_cast<size_t>(dyn[i].d_val); break;
            case detail::kDtHash:    raw_hash = dyn[i].d_val; break;
            case detail::kDtGnuHash: raw_gnu_hash = dyn[i].d_val; break;
            default: break;
        }
    }

    if (syment < sizeof(detail::PortableElf64Sym) || syment > 64U) {
        syment = sizeof(detail::PortableElf64Sym);
    }

    const uintptr_t symtab_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_symtab, syment);
    const uintptr_t strtab_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_strtab, 1U);
    if (symtab_va == 0 || strtab_va == 0) {
        return false;
    }

    const size_t str_avail = detail::elf_segment_remaining(segments, segment_count, strtab_va, kElfPfR);
    if (strsz == 0 || strsz > str_avail) {
        strsz = str_avail;
    }

    uint32_t sym_count = 0;
    if (raw_hash != 0) {
        const uintptr_t hash_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_hash, 8U);
        if (hash_va != 0) {
            const auto *hash_hdr = reinterpret_cast<const uint32_t *>(hash_va);
            if (hash_hdr[1] > 0U && hash_hdr[1] <= 65536U) {
                sym_count = hash_hdr[1]; // nchain == exact .dynsym entry count
            }
        }
    }
    if (sym_count == 0 && raw_gnu_hash != 0) {
        const uintptr_t gnu_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_gnu_hash, 16U);
        if (gnu_va != 0) {
            sym_count = detail::parse_gnu_hash_sym_count(segments, segment_count, gnu_va);
        }
    }
    if (sym_count == 0 && strtab_va > symtab_va) {
        const size_t approx = (strtab_va - symtab_va) / syment;
        sym_count = static_cast<uint32_t>(approx > 1024U ? 1024U : approx);
    }
    if (sym_count == 0) {
        return false;
    }

    out->parsed_dynamic = true;
    out->sym_count = sym_count;

    for (uint32_t i = 0; i < sym_count; ++i) {
        const uintptr_t entry_va = symtab_va + static_cast<size_t>(i) * syment;
        if (!detail::elf_range_has_flags(segments, segment_count, entry_va, sizeof(detail::PortableElf64Sym), kElfPfR)) {
            break;
        }
        const auto *sym = reinterpret_cast<const detail::PortableElf64Sym *>(entry_va);
        if (sym->st_name >= strsz || sym->st_value == 0) {
            continue;
        }
        const uintptr_t name_va = strtab_va + static_cast<size_t>(sym->st_name);
        const size_t name_max = strsz - static_cast<size_t>(sym->st_name);
        const uintptr_t sym_va = detail::resolve_dynamic_ptr(base, segments, segment_count, sym->st_value, 1U);
        if (sym_va == 0) {
            continue;
        }

        if (detail::safe_cstr_equals(segments, segment_count, name_va, name_max, "_kDartIsolateSnapshotInstructions")) {
            out->iso_instr_va = sym_va;
            out->iso_instr_size = static_cast<size_t>(sym->st_size);
        } else if (detail::safe_cstr_equals(segments, segment_count, name_va, name_max, "_kDartVmSnapshotInstructions")) {
            out->vm_instr_va = sym_va;
        } else if (detail::safe_cstr_equals(segments, segment_count, name_va, name_max, "_kDartIsolateSnapshotData")) {
            out->iso_data_va = sym_va;
            out->iso_data_size = static_cast<size_t>(sym->st_size);
        } else if (detail::safe_cstr_equals(segments, segment_count, name_va, name_max, "_kDartVmSnapshotData")) {
            out->vm_data_va = sym_va;
        } else if (detail::safe_cstr_equals(segments, segment_count, name_va, name_max, "_kDartSnapshotBuildId")) {
            out->build_id_va = sym_va;
            out->build_id_size = static_cast<size_t>(sym->st_size);
        }
    }

    return out->iso_instr_va != 0 || out->iso_data_va != 0 || out->build_id_va != 0;
}

/**
 * General pure dlopen-free in-memory ELF PT_DYNAMIC single-symbol resolver.
 * Resolves exported symbols directly from any mapped shared library (e.g. libbinder_ndk.so, libc.so)
 * across Android Bionic linker namespaces without calling dlopen() or relying on RTLD_DEFAULT.
 */
inline uintptr_t resolve_symbol_from_dynamic(
    uintptr_t base,
    const ElfSegment *segments,
    size_t segment_count,
    uintptr_t dynamic_va,
    size_t dynamic_size,
    const char *symbol_name,
    uint32_t req_flags
) {
    if (symbol_name == nullptr || symbol_name[0] == '\0') return 0;
    if (segments == nullptr || segment_count == 0 || dynamic_va == 0 ||
        dynamic_size < sizeof(detail::PortableElf64Dyn)) {
        return 0;
    }
    if (!detail::elf_range_has_flags(segments, segment_count, dynamic_va, dynamic_size, kElfPfR)) {
        return 0;
    }

    uint64_t raw_symtab = 0;
    uint64_t raw_strtab = 0;
    uint64_t raw_hash = 0;
    uint64_t raw_gnu_hash = 0;
    size_t strsz = 0;
    size_t syment = sizeof(detail::PortableElf64Sym);

    const size_t max_dyn = dynamic_size / sizeof(detail::PortableElf64Dyn);
    const auto *dyn = reinterpret_cast<const detail::PortableElf64Dyn *>(dynamic_va);
    for (size_t i = 0; i < max_dyn; ++i) {
        if (dyn[i].d_tag == detail::kDtNull) break;
        switch (dyn[i].d_tag) {
            case detail::kDtSymtab:  raw_symtab = dyn[i].d_val; break;
            case detail::kDtStrtab:  raw_strtab = dyn[i].d_val; break;
            case detail::kDtStrsz:   strsz = static_cast<size_t>(dyn[i].d_val); break;
            case detail::kDtSyment:  syment = static_cast<size_t>(dyn[i].d_val); break;
            case detail::kDtHash:    raw_hash = dyn[i].d_val; break;
            case detail::kDtGnuHash: raw_gnu_hash = dyn[i].d_val; break;
            default: break;
        }
    }

    if (syment < sizeof(detail::PortableElf64Sym) || syment > 64U) {
        syment = sizeof(detail::PortableElf64Sym);
    }

    const uintptr_t symtab_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_symtab, syment);
    const uintptr_t strtab_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_strtab, 1U);
    if (symtab_va == 0 || strtab_va == 0) {
        return 0;
    }

    const size_t str_avail = detail::elf_segment_remaining(segments, segment_count, strtab_va, kElfPfR);
    if (strsz == 0 || strsz > str_avail) {
        strsz = str_avail;
    }

    uint32_t sym_count = 0;
    if (raw_hash != 0) {
        const uintptr_t hash_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_hash, 8U);
        if (hash_va != 0) {
            const auto *hash_hdr = reinterpret_cast<const uint32_t *>(hash_va);
            if (hash_hdr[1] > 0U && hash_hdr[1] <= 65536U) {
                sym_count = hash_hdr[1];
            }
        }
    }
    if (sym_count == 0 && raw_gnu_hash != 0) {
        const uintptr_t gnu_va = detail::resolve_dynamic_ptr(base, segments, segment_count, raw_gnu_hash, 16U);
        if (gnu_va != 0) {
            sym_count = detail::parse_gnu_hash_sym_count(segments, segment_count, gnu_va);
        }
    }
    if (sym_count == 0 && strtab_va > symtab_va) {
        const size_t approx = (strtab_va - symtab_va) / syment;
        sym_count = static_cast<uint32_t>(approx > 4096U ? 4096U : approx);
    }
    if (sym_count == 0) {
        return 0;
    }

    for (uint32_t i = 0; i < sym_count; ++i) {
        const uintptr_t entry_va = symtab_va + static_cast<size_t>(i) * syment;
        if (!detail::elf_range_has_flags(segments, segment_count, entry_va, sizeof(detail::PortableElf64Sym), kElfPfR)) {
            break;
        }
        const auto *sym = reinterpret_cast<const detail::PortableElf64Sym *>(entry_va);
        if (sym->st_shndx == 0 || sym->st_value == 0 || sym->st_name >= strsz) {
            continue;
        }
        const uintptr_t name_va = strtab_va + static_cast<size_t>(sym->st_name);
        const size_t name_max = strsz - static_cast<size_t>(sym->st_name);
        if (!detail::safe_cstr_equals(segments, segment_count, name_va, name_max, symbol_name)) {
            continue;
        }
        if (sym->st_value > static_cast<uint64_t>(UINTPTR_MAX - base)) {
            continue;
        }
        const uintptr_t sym_va = base + static_cast<uintptr_t>(sym->st_value);
        if (detail::elf_range_has_flags(segments, segment_count, sym_va, 1U, req_flags)) {
            return sym_va;
        }
    }
    return 0;
}

/**
 * Symbol-free structural locator for HyperOS 4 com.miui.home Flutter/Dart AOT
 * `_ClearAnimationWidgetState._syncVisibility` and `_ClearAnimationWidgetState.initState`.
 *
 * Returns true ONLY when an unambiguous unique pair (sync_candidates == 1 && init_candidates == 1)
 * is verified and all 3 single-instruction ARM64 patch words are validly encoded.
 */
inline bool locate_recents_hide_clear_sites(
    const uint32_t *insns,
    size_t word_count,
    uint64_t instr_rva,
    RecentsClearLocateResult *out
) {
    if (out == nullptr) return false;
    *out = RecentsClearLocateResult{};
    if (insns == nullptr || word_count < 34) return false;

    size_t matched_sync_idx = 0;
    size_t matched_show_idx = 0;
    size_t matched_hide_idx = 0;
    int32_t matched_fA = 0;
    int32_t matched_fB = 0;
    int32_t matched_fC = 0;
    uint32_t matched_args_ldr = 0;

    // Pass 1: Scan _kDartIsolateSnapshotInstructions for prologues, PP loads, and _syncVisibility.
    for (size_t i = 0; i < word_count; ++i) {
        const uint32_t w0 = insns[i];
        if ((w0 & 0xFFC003E0U) == 0xF9400360U) {
            out->pp_pool_loads++;
        }
        if (i + 1 < word_count && w0 == detail::kDartStpFpLr && insns[i + 1] == detail::kDartMovFpSp) {
            out->dart_prologues++;
        }

        if (i + 34 > word_count) continue;
        if (w0 != detail::kDartStpFpLr || insns[i + 1] != detail::kDartMovFpSp) continue;

        // +0x08: ldur w0, [x1, #fA]
        const uint32_t w2 = insns[i + 2];
        if ((w2 & 0xFFE00FFFU) != 0xB8400020U) continue;
        const int32_t fA = detail::decode_ldur_stur_simm9(w2);
        if (!detail::is_valid_dart_tagged_field(fA)) continue;

        // +0x0c: add x0, x0, x28, lsl #32 ; +0x10: cmp w2, w0
        if (insns[i + 3] != detail::kDartHeapX0 || insns[i + 4] != detail::kCmpW2W0) continue;

        // +0x14 (SITE 1): b.ne +0x14 (-> i + 10)
        int64_t bne_target = 0;
        if (!detail::decode_b_cond_target(insns[i + 5], 1U /* NE */, i + 5, &bne_target) ||
            bne_target != static_cast<int64_t>(i + 10)) {
            continue;
        }

        // +0x18..+0x24: early return void epilogue
        if (!detail::is_dart_void_epilogue(insns, i + 6)) continue;

        // +0x28: stur w2, [x1, #fA]
        const uint32_t w10 = insns[i + 10];
        if ((w10 & 0xFFE00FFFU) != 0xB8000022U || detail::decode_ldur_stur_simm9(w10) != fA) {
            continue;
        }

        // +0x2c: stur w2, [x1, #fB]
        const uint32_t w11 = insns[i + 11];
        if ((w11 & 0xFFE00FFFU) != 0xB8000022U) continue;
        const int32_t fB = detail::decode_ldur_stur_simm9(w11);
        if (!detail::is_valid_dart_tagged_field(fB) || fB == fA) continue;

        // +0x30 (SITE 2): tbnz w2, #4, +0x28 (-> i + 22)
        int64_t tbnz_target = 0;
        if (!detail::decode_tbnz_w2_bit4_target(insns[i + 12], i + 12, &tbnz_target) ||
            tbnz_target != static_cast<int64_t>(i + 22)) {
            continue;
        }

        // +0x34: ldur w0, [x1, #fC] (AnimationController field)
        const uint32_t w13 = insns[i + 13];
        if ((w13 & 0xFFE00FFFU) != 0xB8400020U) continue;
        const int32_t fC = detail::decode_ldur_stur_simm9(w13);
        if (!detail::is_valid_dart_tagged_field(fC) || fC == fA || fC == fB) continue;

        // +0x38..+0x4c: null-check controller and prepare show call
        if (insns[i + 14] != detail::kDartHeapX0) continue;
        const uint32_t w15_sentinel = insns[i + 15];
        if ((w15_sentinel & 0xFFC003FFU) != 0xF9400370U) continue; // ldr x16, [x27, #imm]
        if (insns[i + 16] != detail::kCmpW0W16) continue;
        int64_t throw1_target = 0;
        if (!detail::decode_b_cond_target(insns[i + 17], 0U /* EQ */, i + 17, &throw1_target)) {
            continue;
        }
        if (insns[i + 18] != detail::kMovX1X0) continue;
        const uint32_t w19_args = insns[i + 19];
        if ((w19_args & 0xFFC003FFU) != 0xF9400364U) continue; // ldr x4, [x27, #imm]

        // +0x50: bl <show_fn>
        int64_t show_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 20], true, i + 20, &show_target) ||
            !detail::is_dart_prologue_at(insns, word_count, show_target)) {
            continue;
        }

        // +0x54: b +0x24 (-> i + 30)
        int64_t b_epilogue_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 21], false, i + 21, &b_epilogue_target) ||
            b_epilogue_target != static_cast<int64_t>(i + 30)) {
            continue;
        }

        // +0x58..+0x70: mirror null-check for hide arm (bit 4 == 1 / false)
        if (insns[i + 22] != w13 ||
            insns[i + 23] != detail::kDartHeapX0 ||
            insns[i + 24] != w15_sentinel ||
            insns[i + 25] != detail::kCmpW0W16) {
            continue;
        }
        int64_t throw2_target = 0;
        if (!detail::decode_b_cond_target(insns[i + 26], 0U /* EQ */, i + 26, &throw2_target)) {
            continue;
        }
        if (insns[i + 27] != detail::kMovX1X0 || insns[i + 28] != w19_args) {
            continue;
        }

        // +0x74: bl <hide_fn> (must differ from show_fn and start with Dart prologue)
        int64_t hide_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 29], true, i + 29, &hide_target) ||
            hide_target == show_target ||
            !detail::is_dart_prologue_at(insns, word_count, hide_target)) {
            continue;
        }

        // +0x78..+0x84: normal return epilogue
        if (!detail::is_dart_void_epilogue(insns, i + 30)) continue;

        out->sync_candidates++;
        if (out->sync_candidates == 1) {
            matched_sync_idx = i;
            matched_show_idx = static_cast<size_t>(show_target);
            matched_hide_idx = static_cast<size_t>(hide_target);
            matched_fA = fA;
            matched_fB = fB;
            matched_fC = fC;
            matched_args_ldr = w19_args;
        }
    }

    if (out->sync_candidates != 1) {
        out->patch_candidates = out->sync_candidates;
        return false;
    }

    // Pass 2: Locate exact `_ClearAnimationWidgetState.initState` tail invoking `show_fn`
    // with the same `fB`, `fC`, and `ldr x4, [x27, #imm]` args descriptor.
    size_t matched_init_idx = 0;
    for (size_t j = 0; j + 11 <= word_count; ++j) {
        // +0x00: ldur x0, [x29, #local]
        if ((insns[j + 0] & 0xFFE00FFFU) != 0xF84003A0U) continue;
        // +0x04: add x1, x22, #0x20 (Dart `true`)
        if (insns[j + 1] != detail::kDartTrueX1) continue;
        // +0x08: stur w1, [x0, #fB]
        if ((insns[j + 2] & 0xFFE00FFFU) != 0xB8000001U ||
            detail::decode_ldur_stur_simm9(insns[j + 2]) != matched_fB) {
            continue;
        }
        // +0x0c: ldur w1, [x0, #fC]
        if ((insns[j + 3] & 0xFFE00FFFU) != 0xB8400001U ||
            detail::decode_ldur_stur_simm9(insns[j + 3]) != matched_fC) {
            continue;
        }
        // +0x10: add x1, x1, x28, lsl #32
        if (insns[j + 4] != detail::kDartHeapX1) continue;
        // +0x14: identical ldr x4, [x27, #imm]
        if (insns[j + 5] != matched_args_ldr) continue;
        // +0x18 (SITE 3): bl <show_fn>
        int64_t bl_target = 0;
        if (!detail::decode_b_or_bl_target(insns[j + 6], true, j + 6, &bl_target) ||
            bl_target != static_cast<int64_t>(matched_show_idx)) {
            continue;
        }
        // +0x1c..+0x28: Dart void return epilogue
        if (!detail::is_dart_void_epilogue(insns, j + 7)) continue;

        out->init_candidates++;
        if (out->init_candidates == 1) {
            matched_init_idx = j;
        }
    }

    if (out->init_candidates != 1) {
        out->patch_candidates = out->init_candidates;
        return false;
    }

    uint32_t patch1 = 0;
    uint32_t patch2 = 0;
    uint32_t patch3 = 0;
    // Site 1: sync+0x14 (b.ne +0x14) -> b +0x14 (+5 words), bypasses early-return cache hit
    if (!detail::encode_b_or_bl(false, 5, &patch1)) return false;
    // Site 2: sync+0x30 (tbnz w2,#4,+0x28) -> b +0x28 (+10 words), always takes hide_fn arm
    if (!detail::encode_b_or_bl(false, 10, &patch2)) return false;
    // Site 3: init+0x18 (bl show_fn) -> bl hide_fn, hides button immediately on widget init
    const int64_t site3_delta =
        static_cast<int64_t>(matched_hide_idx) - static_cast<int64_t>(matched_init_idx + 6);
    if (!detail::encode_b_or_bl(true, site3_delta, &patch3)) return false;

    out->patch_candidates = 1;
    out->sync_rva = instr_rva + static_cast<uint64_t>(matched_sync_idx) * 4U;
    out->init_rva = instr_rva + static_cast<uint64_t>(matched_init_idx) * 4U;
    out->show_fn_rva = instr_rva + static_cast<uint64_t>(matched_show_idx) * 4U;
    out->hide_fn_rva = instr_rva + static_cast<uint64_t>(matched_hide_idx) * 4U;
    out->field_a_off = matched_fA;
    out->field_b_off = matched_fB;
    out->controller_field_off = matched_fC;

    out->site1_early_return.rva = instr_rva + static_cast<uint64_t>(matched_sync_idx + 5) * 4U;
    out->site1_early_return.expected_word = insns[matched_sync_idx + 5];
    out->site1_early_return.patch_word = patch1;

    out->site2_branch_hide.rva = instr_rva + static_cast<uint64_t>(matched_sync_idx + 12) * 4U;
    out->site2_branch_hide.expected_word = insns[matched_sync_idx + 12];
    out->site2_branch_hide.patch_word = patch2;

    out->site3_init_call.rva = instr_rva + static_cast<uint64_t>(matched_init_idx + 6) * 4U;
    out->site3_init_call.expected_word = insns[matched_init_idx + 6];
    out->site3_init_call.patch_word = patch3;

    return true;
}

/**
 * Symbol-free 4-node linked structural locator for HyperOS 4 com.miui.home Flutter/Dart AOT
 * `RecentsPageState._insertClearButtonOverlay` (dead-result call-site NOP) and
 * `RecentsPageState._buildFoldDockClearContainer` (early empty-widget return).
 *
 * Returns true ONLY when an unambiguous unique linked graph (`patch_candidates == 1`) is verified,
 * every call site to `_insertClearButtonOverlay` has a verified dead return value in `x0`, and
 * no PC-relative branch in the executable image targets the overwritten 4-instruction fold header.
 */
inline bool locate_recents_disable_clear_sites(
    const uint32_t *insns,
    size_t word_count,
    uint64_t instr_rva,
    RecentsDisableClearLocateResult *out
) {
    if (out == nullptr) return false;
    *out = RecentsDisableClearLocateResult{};
    if (insns == nullptr || word_count < 80) return false;

    size_t matched_fold_idx = 0;
    size_t matched_helper_idx = 0;
    size_t matched_overlay_idx = 0;
    uint32_t matched_empty_insn = 0;
    size_t matched_call_count = 0;
    size_t matched_calls[kMaxDisableClearCallSites] = {0};

    // Pass 1: Locate candidate `_buildFoldDockClearContainer` functions (Node A) and verify
    // linked `shouldShowFoldClear` helper (Node B), caller block (Node C), and `_insertClearButtonOverlay` (Node D).
    for (size_t i = 0; i + 54 <= word_count; ++i) {
        if (insns[i + 0] != detail::kDartStpFpLr || insns[i + 1] != detail::kDartMovFpSp) continue;

        // +0x08: sub x15, x15, #frame (positive multiple of 8)
        const uint32_t w2 = insns[i + 2];
        if ((w2 & 0xFFC003FFU) != 0xD10001EFU) continue;
        const int32_t frame = static_cast<int32_t>((w2 >> 10) & 0xFFFU);
        if (frame <= 0 || (frame & 7) != 0) continue;

        // +0x0c..+0x28: save args into context(2)
        if (insns[i + 3] != detail::kMovX0X1) continue;
        if ((insns[i + 4] & 0xFFE00FFFU) != 0xF80003A1U) continue;
        const int32_t loc1 = detail::decode_ldur_stur_simm9(insns[i + 4]);
        if (!detail::is_valid_negative_local(loc1, frame)) continue;

        if (insns[i + 5] != detail::kMovX1X2) continue;
        if ((insns[i + 6] & 0xFFE00FFFU) != 0xF80003A2U) continue;
        const int32_t loc2 = detail::decode_ldur_stur_simm9(insns[i + 6]);
        if (!detail::is_valid_negative_local(loc2, frame)) continue;

        if (insns[i + 7] != 0xD2800041U) continue; // mov x1, #2
        int64_t alloc_ctx_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 8], true, i + 8, &alloc_ctx_target) ||
            alloc_ctx_target < 0 || static_cast<size_t>(alloc_ctx_target) >= word_count) {
            continue;
        }
        if (insns[i + 9] != detail::kMovX1X0) continue;
        if ((insns[i + 10] & 0xFFE00FFFU) != 0xF84003A0U ||
            detail::decode_ldur_stur_simm9(insns[i + 10]) != loc1) {
            continue;
        }
        if ((insns[i + 11] & 0xFFE00FFFU) != 0xF80003A1U) continue;
        const int32_t loc3 = detail::decode_ldur_stur_simm9(insns[i + 11]);
        if (!detail::is_valid_negative_local(loc3, frame)) continue;

        if ((insns[i + 12] & 0xFFE00FFFU) != 0xB8000020U ||
            !detail::is_valid_dart_tagged_field(detail::decode_ldur_stur_simm9(insns[i + 12]))) {
            continue;
        }
        if ((insns[i + 13] & 0xFFE00FFFU) != 0xF84003A0U ||
            detail::decode_ldur_stur_simm9(insns[i + 13]) != loc2) {
            continue;
        }
        if ((insns[i + 14] & 0xFFE00FFFU) != 0xB8000020U ||
            !detail::is_valid_dart_tagged_field(detail::decode_ldur_stur_simm9(insns[i + 14]))) {
            continue;
        }

        // +0x3c..+0x7c: lazy singleton load
        const uint32_t w_3c = insns[i + 15];
        const uint32_t w_40 = insns[i + 16];
        if ((w_3c & 0xFFC003FFU) != 0xF9400342U || (w_40 & 0xFFC003FFU) != 0xF9400042U) continue;
        if (insns[i + 17] != detail::kCmpW2W22) continue;
        int64_t bne_loaded = 0;
        if (!detail::decode_b_cond_target(insns[i + 18], 1U /* NE */, i + 18, &bne_loaded) ||
            bne_loaded != static_cast<int64_t>(i + 31)) {
            continue;
        }

        const uint32_t w_4c = insns[i + 19];
        const uint32_t w_50 = insns[i + 20];
        const uint32_t w_54 = insns[i + 21];
        if ((w_4c & 0xFFC003FFU) != 0xF9400340U ||
            (w_50 & 0xFFC003FFU) != 0xF9400000U ||
            (w_54 & 0xFFC003FFU) != 0xF9400370U) {
            continue;
        }
        if (insns[i + 22] != detail::kCmpW0W16) continue;
        int64_t bne_inited = 0;
        if (!detail::decode_b_cond_target(insns[i + 23], 1U /* NE */, i + 23, &bne_inited) ||
            bne_inited != static_cast<int64_t>(i + 26)) {
            continue;
        }
        const uint32_t w_60 = insns[i + 24];
        if ((w_60 & 0xFFC003FFU) != 0xF9400362U) continue;
        int64_t late_throw_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 25], true, i + 25, &late_throw_target) ||
            late_throw_target < 0 || static_cast<size_t>(late_throw_target) >= word_count) {
            continue;
        }
        const uint32_t w_68 = insns[i + 26];
        const uint32_t w_6c = insns[i + 27];
        const uint32_t w_70 = insns[i + 28];
        if ((w_68 & 0xFFC003FFU) != 0xF9400370U ||
            w_6c != 0xF90001F0U ||
            (w_70 & 0xFFC003FFU) != 0xF9400364U) {
            continue;
        }
        int64_t init_singleton_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 29], true, i + 29, &init_singleton_target) ||
            init_singleton_target < 0 || static_cast<size_t>(init_singleton_target) >= word_count) {
            continue;
        }
        int64_t b_skip_mov = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 30], false, i + 30, &b_skip_mov) ||
            b_skip_mov != static_cast<int64_t>(i + 32)) {
            continue;
        }
        if (insns[i + 31] != detail::kMovX0X2) continue;

        // +0x80..+0xa4: fold dock flag + helper call + empty widget return arm
        const uint32_t w_80 = insns[i + 32];
        if ((w_80 & 0xFFE00FFFU) != 0xB8400001U ||
            !detail::is_valid_dart_tagged_field(detail::decode_ldur_stur_simm9(w_80))) {
            continue;
        }
        if (insns[i + 33] != detail::kDartHeapX1) continue;
        int64_t tbz_fold = 0;
        if (!detail::decode_tbz_tbnz_bit4_target(insns[i + 34], false, 1U, i + 34, &tbz_fold) ||
            tbz_fold != static_cast<int64_t>(i + 38)) {
            continue;
        }
        if ((insns[i + 35] & 0xFFE00FFFU) != 0xF84003A1U ||
            detail::decode_ldur_stur_simm9(insns[i + 35]) != loc2) {
            continue;
        }
        int64_t helper_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 36], true, i + 36, &helper_target) ||
            helper_target == init_singleton_target ||
            !detail::is_dart_prologue_at(insns, word_count, helper_target)) {
            continue;
        }
        int64_t tbz_helper = 0;
        if (!detail::decode_tbz_tbnz_bit4_target(insns[i + 37], false, 0U, i + 37, &tbz_helper) ||
            tbz_helper != static_cast<int64_t>(i + 42)) {
            continue;
        }

        // +0x98..+0xa4: original constant empty-widget return arm
        const uint32_t empty_insn = insns[i + 38];
        if ((empty_insn & 0xFFC003FFU) != 0xF9400360U) continue; // ldr x0, [x27, #imm]
        if (!detail::is_dart_epilogue_3(insns, i + 39)) continue;

        // +0xa8..+0xd4: closure widget builder return arm
        int64_t alloc_widget_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 42], true, i + 42, &alloc_widget_target) ||
            alloc_widget_target < 0 || static_cast<size_t>(alloc_widget_target) >= word_count) {
            continue;
        }
        if ((insns[i + 43] & 0xFFE00FFFU) != 0xF84003A2U ||
            detail::decode_ldur_stur_simm9(insns[i + 43]) != loc3) {
            continue;
        }
        if ((insns[i + 44] & 0xFFC003FFU) != 0x91400361U ||
            (insns[i + 45] & 0xFFC003FFU) != 0xF9400021U) {
            continue;
        }
        if ((insns[i + 46] & 0xFFE00FFFU) != 0xF80003A0U ||
            detail::decode_ldur_stur_simm9(insns[i + 46]) != loc1) {
            continue;
        }
        int64_t alloc_closure_target = 0;
        if (!detail::decode_b_or_bl_target(insns[i + 47], true, i + 47, &alloc_closure_target) ||
            alloc_closure_target < 0 || static_cast<size_t>(alloc_closure_target) >= word_count ||
            alloc_closure_target == alloc_ctx_target ||
            alloc_closure_target == alloc_widget_target) {
            continue;
        }
        if (insns[i + 48] != detail::kMovX1X0) continue;
        if ((insns[i + 49] & 0xFFE00FFFU) != 0xF84003A0U ||
            detail::decode_ldur_stur_simm9(insns[i + 49]) != loc1) {
            continue;
        }
        if ((insns[i + 50] & 0xFFE00FFFU) != 0xB8000001U ||
            !detail::is_valid_dart_tagged_field(detail::decode_ldur_stur_simm9(insns[i + 50]))) {
            continue;
        }
        if (!detail::is_dart_epilogue_3(insns, i + 51)) continue;

        // Node B: Verify `shouldShowFoldClear` helper shares exact singleton loader & returns bool.
        const size_t h = static_cast<size_t>(helper_target);
        if (h + 40 > word_count) continue;
        if (insns[h + 15] != detail::kDartFalseX0 || !detail::is_dart_epilogue_3(insns, h + 16)) {
            continue;
        }
        if ((insns[h + 19] & 0xFFC003FFU) != 0xF9400340U || ((insns[h + 19] ^ w_3c) & 0x3FFC00U) != 0U) {
            continue;
        }
        if ((insns[h + 20] & 0xFFC003FFU) != 0xF9400000U || ((insns[h + 20] ^ w_40) & 0x3FFC00U) != 0U) {
            continue;
        }
        if (insns[h + 21] != detail::kCmpW0W22) continue;
        if (insns[h + 23] != w_4c || insns[h + 24] != w_50 || insns[h + 25] != w_54) continue;
        if (insns[h + 28] != w_60) continue;
        int64_t h_late = 0;
        if (!detail::decode_b_or_bl_target(insns[h + 29], true, h + 29, &h_late) ||
            h_late != late_throw_target) {
            continue;
        }
        if (insns[h + 30] != w_68 || insns[h + 31] != w_6c || insns[h + 32] != w_70) continue;
        int64_t h_init = 0;
        if (!detail::decode_b_or_bl_target(insns[h + 33], true, h + 33, &h_init) ||
            h_init != init_singleton_target) {
            continue;
        }
        bool helper_has_true_ret = false;
        const size_t h_limit = (h + 128 < word_count) ? (h + 128) : word_count;
        for (size_t k = h + 34; k + 4 <= h_limit; ++k) {
            if (k > h + 34 && insns[k] == detail::kDartStpFpLr && insns[k + 1] == detail::kDartMovFpSp) {
                break;
            }
            if (insns[k] == detail::kDartTrueX0 && detail::is_dart_epilogue_3(insns, k + 1)) {
                helper_has_true_ret = true;
                break;
            }
        }
        if (!helper_has_true_ret) continue;

        out->fold_candidates++;

        // Node C: Find linked caller block sharing exact singleton + fold_flag check calling `_insertClearButtonOverlay`.
        uint32_t local_overlay_matches = 0;
        size_t local_overlay_idx = 0;
        for (size_t pos = 26; pos + 4 <= word_count; ++pos) {
            const uint32_t cw0 = insns[pos - 26];
            if ((cw0 & 0xFFC003FFU) != 0xF9400340U || ((cw0 ^ w_3c) & 0x3FFC00U) != 0U) continue;
            const uint32_t cw1 = insns[pos - 25];
            if ((cw1 & 0xFFC003FFU) != 0xF9400000U || ((cw1 ^ w_40) & 0x3FFC00U) != 0U) continue;
            if (insns[pos - 24] != detail::kCmpW0W22) continue;
            if (insns[pos - 22] != w_4c || insns[pos - 21] != w_50 || insns[pos - 20] != w_54) continue;
            if (insns[pos - 17] != w_60) continue;
            if (insns[pos - 15] != w_68 || insns[pos - 14] != w_6c || insns[pos - 13] != w_70) continue;
            int64_t c_init = 0;
            if (!detail::decode_b_or_bl_target(insns[pos - 12], true, pos - 12, &c_init) ||
                c_init != init_singleton_target) {
                continue;
            }
            if (insns[pos - 11] != w_80 || insns[pos - 10] != detail::kDartHeapX1) continue;
            int64_t tbnz_non_fold = 0;
            if (!detail::decode_tbz_tbnz_bit4_target(insns[pos - 9], true, 1U, pos - 9, &tbnz_non_fold) ||
                tbnz_non_fold != static_cast<int64_t>(pos - 3)) {
                continue;
            }
            const uint32_t c_ldur_ctx = insns[pos - 3];
            const uint32_t c_ldur_this = insns[pos - 2];
            if ((c_ldur_ctx & 0xFFE00FFFU) != 0xF84003A0U) continue;
            if ((c_ldur_this & 0xFFE00FFFU) != 0xB8400001U ||
                !detail::is_valid_dart_tagged_field(detail::decode_ldur_stur_simm9(c_ldur_this))) {
                continue;
            }
            if (insns[pos - 1] != detail::kDartHeapX1) continue;
            if (insns[pos + 1] != c_ldur_ctx ||
                insns[pos + 2] != c_ldur_this ||
                insns[pos + 3] != detail::kDartHeapX1) {
                continue;
            }

            int64_t ov_target = 0;
            if (!detail::decode_b_or_bl_target(insns[pos], true, pos, &ov_target) ||
                !detail::is_dart_prologue_at(insns, word_count, ov_target)) {
                continue;
            }

            // Node D: Verify `_insertClearButtonOverlay` structure (entry null guard + insert + global owner write).
            const size_t ov = static_cast<size_t>(ov_target);
            if (ov + 30 > word_count) continue;
            if ((insns[ov + 2] & 0xFFC003FFU) != 0xD10001EFU) continue;
            const int32_t ov_frame = static_cast<int32_t>((insns[ov + 2] >> 10) & 0xFFFU);
            if (ov_frame <= 0 || (ov_frame & 7) != 0) continue;
            if ((insns[ov + 3] & 0xFFE00FFFU) != 0xF80003A1U) continue;
            const int32_t ov_this_loc = detail::decode_ldur_stur_simm9(insns[ov + 3]);
            if (!detail::is_valid_negative_local(ov_this_loc, ov_frame)) continue;

            uint32_t ov_tail_hits = 0;
            const size_t ov_limit = (ov + 512 < word_count) ? (ov + 512) : word_count;
            for (size_t t = ov + 22; t + 4 <= ov_limit; ++t) {
                if (insns[t] == detail::kDartStpFpLr && insns[t + 1] == detail::kDartMovFpSp) {
                    break;
                }
                if (!detail::is_dart_void_epilogue(insns, t)) continue;

                // t-1: str x1, [x2, #owner_slot] ; t-2: ldr x2, [x26, #thr_fields] ; t-3: ldur x1, [x29, #ov_this_loc]
                const uint32_t tw_str = insns[t - 1];
                const uint32_t tw_thr = insns[t - 2];
                if ((tw_str & 0xFFC003FFU) != 0xF9000041U || (tw_thr & 0xFFC003FFU) != 0xF9400342U) {
                    continue;
                }
                if ((insns[t - 3] & 0xFFE00FFFU) != 0xF84003A1U ||
                    detail::decode_ldur_stur_simm9(insns[t - 3]) != ov_this_loc) {
                    continue;
                }
                // t-4: bl <OverlayState.insert> ; t-5: ldr x4, [x27, #args]
                int64_t insert_target = 0;
                if (!detail::decode_b_or_bl_target(insns[t - 4], true, t - 4, &insert_target) ||
                    !detail::is_dart_prologue_at(insns, word_count, insert_target)) {
                    continue;
                }
                if ((insns[t - 5] & 0xFFC003FFU) != 0xF9400364U) continue;
                // t-6: ldur x2, [x29, #entry_loc] ; t-7: ldur x1, [x29, #overlay_loc]
                if ((insns[t - 6] & 0xFFE00FFFU) != 0xF84003A2U ||
                    (insns[t - 7] & 0xFFE00FFFU) != 0xF84003A1U) {
                    continue;
                }
                const int32_t entry_loc = detail::decode_ldur_stur_simm9(insns[t - 6]);
                const int32_t overlay_loc = detail::decode_ldur_stur_simm9(insns[t - 7]);
                if (!detail::is_valid_negative_local(entry_loc, ov_frame) ||
                    !detail::is_valid_negative_local(overlay_loc, ov_frame)) {
                    continue;
                }
                // t-8: stur w0, [x3, #flag_field] ; t-9: add x0, x22, #0x30 (false)
                if ((insns[t - 8] & 0xFFE00FFFU) != 0xB8000060U ||
                    !detail::is_valid_dart_tagged_field(detail::decode_ldur_stur_simm9(insns[t - 8])) ||
                    insns[t - 9] != detail::kDartFalseX0) {
                    continue;
                }
                // t-16: stur w0, [x3, #entry_field] ; t-17: ldur x3, [x29, #ov_this_loc] ; t-18: ldur x0, [x29, #entry_loc]
                if ((insns[t - 16] & 0xFFE00FFFU) != 0xB8000060U) continue;
                const int32_t entry_field = detail::decode_ldur_stur_simm9(insns[t - 16]);
                if (!detail::is_valid_dart_tagged_field(entry_field)) continue;
                if ((insns[t - 17] & 0xFFE00FFFU) != 0xF84003A3U ||
                    detail::decode_ldur_stur_simm9(insns[t - 17]) != ov_this_loc) {
                    continue;
                }
                if ((insns[t - 18] & 0xFFE00FFFU) != 0xF84003A0U ||
                    detail::decode_ldur_stur_simm9(insns[t - 18]) != entry_loc) {
                    continue;
                }

                // Confirm matching `_clearButtonEntry != null` guard and global owner load earlier in `ov`.
                bool found_entry_guard = false;
                bool found_owner_load = false;
                for (size_t s = ov + 4; s + 3 <= t - 18; ++s) {
                    const uint32_t sw0 = insns[s];
                    if ((sw0 & 0xFFE00FFFU) == 0xB8400003U &&
                        detail::decode_ldur_stur_simm9(sw0) == entry_field &&
                        insns[s + 1] == detail::kDartHeapX3 &&
                        insns[s + 2] == detail::kCmpW3W22) {
                        found_entry_guard = true;
                    }
                    if ((sw0 & 0xFFC003FFU) == 0xF9400341U &&
                        ((sw0 ^ tw_thr) & 0x3FFC00U) == 0U &&
                        (insns[s + 1] & 0xFFC003FFU) == 0xF9400021U &&
                        ((insns[s + 1] ^ tw_str) & 0x3FFC00U) == 0U) {
                        found_owner_load = true;
                    }
                }
                if (found_entry_guard && found_owner_load) {
                    ov_tail_hits++;
                }
            }

            if (ov_tail_hits != 1) continue;

            if (local_overlay_matches == 0 || local_overlay_idx == ov) {
                local_overlay_idx = ov;
                local_overlay_matches++;
            } else {
                // Conflicting distinct overlay targets for the same fold candidate -> ambiguous.
                local_overlay_matches = 2;
                break;
            }
        }

        if (local_overlay_matches != 1) continue;

        // Safety Gate 1: Collect ALL `bl <overlay_fn>` call sites across the entire image and
        // confirm every single call site immediately overwrites `x0` (dead return value).
        size_t call_count = 0;
        size_t calls[kMaxDisableClearCallSites] = {0};
        bool all_calls_safe = true;
        for (size_t k = 0; k < word_count; ++k) {
            int64_t bl_t = 0;
            if (!detail::decode_b_or_bl_target(insns[k], true, k, &bl_t)) continue;
            if (bl_t != static_cast<int64_t>(local_overlay_idx)) continue;
            if (call_count >= kMaxDisableClearCallSites || k + 1 >= word_count ||
                !detail::is_dead_x0_overwrite(insns[k + 1])) {
                all_calls_safe = false;
                break;
            }
            calls[call_count++] = k;
        }
        if (!all_calls_safe || call_count == 0) continue;

        // Safety Gate 2: Ensure NO PC-relative branch in the executable image targets
        // any instruction inside the overwritten fold header [i + 2, i + 6).
        bool branch_into_fold_header = false;
        const int64_t f_lo = static_cast<int64_t>(i + 2);
        const int64_t f_hi = static_cast<int64_t>(i + 6);
        for (size_t k = 0; k < word_count; ++k) {
            int64_t bt = 0;
            if (detail::decode_any_pc_branch_target(insns[k], k, &bt) && bt >= f_lo && bt < f_hi) {
                branch_into_fold_header = true;
                break;
            }
        }
        if (branch_into_fold_header) continue;

        out->overlay_candidates++;
        out->patch_candidates++;
        if (out->patch_candidates == 1) {
            matched_fold_idx = i;
            matched_helper_idx = h;
            matched_overlay_idx = local_overlay_idx;
            matched_empty_insn = empty_insn;
            matched_call_count = call_count;
            for (size_t c = 0; c < call_count; ++c) {
                matched_calls[c] = calls[c];
            }
        }
    }

    if (out->patch_candidates != 1) {
        return false;
    }

    out->fold_fn_rva = instr_rva + static_cast<uint64_t>(matched_fold_idx) * 4U;
    out->helper_fn_rva = instr_rva + static_cast<uint64_t>(matched_helper_idx) * 4U;
    out->overlay_fn_rva = instr_rva + static_cast<uint64_t>(matched_overlay_idx) * 4U;
    out->empty_widget_insn = matched_empty_insn;
    out->overlay_call_count = matched_call_count;

    for (size_t c = 0; c < matched_call_count; ++c) {
        const size_t idx = matched_calls[c];
        out->overlay_call_sites[c].rva = instr_rva + static_cast<uint64_t>(idx) * 4U;
        out->overlay_call_sites[c].expected_word = insns[idx];
        out->overlay_call_sites[c].patch_word = detail::kArm64Nop;
    }

    const uint32_t fold_patch_words[4] = {
        matched_empty_insn,
        detail::kDartRestoreSp,
        detail::kDartLdpFpLr,
        detail::kArm64Ret
    };
    for (size_t w = 0; w < 4; ++w) {
        const size_t idx = matched_fold_idx + 2 + w;
        out->fold_early_ret_sites[w].rva = instr_rva + static_cast<uint64_t>(idx) * 4U;
        out->fold_early_ret_sites[w].expected_word = insns[idx];
        out->fold_early_ret_sites[w].patch_word = fold_patch_words[w];
    }

    return true;
}

} // namespace hypergo

#endif // HYPERGO_DART_RECENTS_LOCATOR_H
