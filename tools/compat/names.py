"""Checks the names of the system that the code of HyperGO is written with against every version in _refs/apps.

    python tools/compat/names.py            says which classes, methods, fields and resources are missing, and where
    python tools/compat/names.py --write    writes down in which versions each name is, for SystemNamesTest

It needs neither a phone nor a build, only the apps that archive.py keeps. Names that are missing on purpose are in
app/src/test/resources/system_names/exempt.txt, each with a reason. What is found by hook/compat is left to check.py.
See docs/compat.md.
"""
import argparse
import re
import struct
import sys
import zipfile
from collections import defaultdict
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from archive import INDEX, REGISTRY, ROOT, STORE, load

HOOKS = REGISTRY.parent
NAMES = ROOT / "app/src/test/resources/system_names"
PATTERNS, EXEMPT, LIST = NAMES / "patterns.txt", NAMES / "exempt.txt", NAMES / "names.txt"
SHELL = "Miui-WindowManager-Shell.jar"
NEEDED = {"com.android.systemui": SHELL, "com.android.phone": "telephony-common.jar"}
SERVICES = ("services.jar", "miui-services.jar")
SYSTEM_UI, PLUGIN = "com.android.systemui", "miui.systemui.plugin"
# The numbers that R8 puts behind a name. ReflectHelper looks past them as well.
R8 = re.compile(r"(?:\$\d+)+$")


# The code. SystemNamesTest does the same in Kotlin, so that both see the same names.

TOKENS = re.compile(r'"""[\s\S]*?"""|"[^"\\\n]*(?:\\.[^"\\\n]*)*"|//[^\n]*|/\*[\s\S]*?\*/')
CONSTANT = re.compile(r'\bval (\w+)(?:: String)? = "([^"\n]+)"')
INSERTED = re.compile(r"(?<!\\)\$(?:\{(?:\w+\.)?(\w+)\}|(\w+))")


def uncommented(text):
    return TOKENS.sub(lambda m: m[0] if m[0][0] == '"' else re.sub(r"[^\n]", " ", m[0]), text)


def insert(text, constants):
    return INSERTED.sub(lambda m: constants.get(m[1] or m[2], m[0]), text)


def sources():
    """{file: its code}, without comments and with the constants put in."""
    texts = {f: uncommented(f.read_text(encoding="utf-8")) for f in sorted(HOOKS.rglob("*.kt"))
             if f.parent.name != "compat" and f.name != "ReflectHelper.kt"}
    beside = defaultdict(dict)
    for file, text in texts.items():
        beside[file.parent].update(CONSTANT.findall(text))
    result = {}
    for file, text in texts.items():
        constants = {**beside[file.parent], **dict(CONSTANT.findall(text))}
        for _ in range(3):
            constants = {k: insert(v, constants) for k, v in constants.items()}
        result[file] = insert(text, constants).replace("\\$", "$")
    return result


def patterns():
    rows = [line.split("\t") for line in PATTERNS.read_text(encoding="utf-8").splitlines() if line and line[0] != "#"]
    return [(r[0], re.compile(r[1]), re.compile(r[2]) if len(r) > 2 else None) for r in rows]


def uses(text, rules):
    """(kind, name, where, what it is looked for in)"""
    for kind, pattern, each in rules:
        for m in pattern.finditer(text):
            owner = (m[1] or "").strip() if pattern.groups > 1 else ""
            if each:
                for one in each.finditer(m[pattern.groups]):
                    yield kind, one[1], m.start(pattern.groups) + one.start(1), owner
            else:
                yield kind, m[pattern.groups], m.start(pattern.groups), owner


# Which class a variable of the code stands for, as far as that can be told by reading.

LOADED = re.compile(r'\b(?:\w*[lL]oadClass\w*|forName|cls|type)\s*\(([^()]*(?:\([^()]*\)[^()]*)*)\)')
BOUND = re.compile(r"(?:[^\S\n]*\?:[^\n{]*)?\s*\?\.\s*(?:let|also|run)\s*\{\s*(\w+)\s*->")
ASSIGNED = re.compile(r"\bva[lr] (\w+)(?:: [^=\n]*)? =\s*(?:ReflectHelper\s*\.\s*)?$")
OTHER = re.compile(r"\{\s*(\w+)\s*->|\bfor \((\w+) in|\bva[lr] (\w+)\b|\b(\w+): ")
QUOTED = re.compile(r'"((?:[a-z]\w*\.)*[A-Z][\w$]*)"')


def variables(text):
    """[(where, variable, class or None)], in order."""
    found = []
    for m in LOADED.finditer(text):
        name = QUOTED.search(m[1])
        after, before = BOUND.match(text, m.end()), ASSIGNED.search(text[max(0, m.start() - 120):m.start()])
        if after or before:
            found.append((after.end() if after else m.end(), (after or before)[1], name[1] if name else None))
    known = {(v, w) for w, v, _ in found}
    for m in OTHER.finditer(text):
        if (m[m.lastindex], m.end()) not in known:
            found.append((m.end(), m[m.lastindex], None))
    return sorted(found, key=lambda f: f[0])


def scopes(code):
    """{file: the packages it runs in}, from the list of the strategies and from who uses whom."""
    text = REGISTRY.read_text(encoding="utf-8")
    where = defaultdict(set)
    parts = [("system", text[text.index("fun system()"):text.index("fun of(")]),
             (SYSTEM_UI, text[text.index("private fun systemUi()"):])]
    parts += re.findall(r'^\s+"([a-z][\w.]+)" -> (listOf\((?:[^()]|\([^()]*\))*\))', text, re.M)
    for package, part in parts:
        for name in re.findall(r"\b([A-Z]\w+)(?:\.\w+)?\(", part):
            where[name].add(package)
    top = re.compile(r"^(?:\w+ )*(?:class|object|interface|fun|val)(?: <[^>]*>)? (?:\w+\.)?(\w+)", re.M)
    names = {f: set(top.findall(t)) | {f.stem} for f, t in code.items()}
    words = {f: set(re.findall(r"\w+", t)) for f, t in code.items()}
    result = {f: set(where.get(f.stem, ())) for f in code}
    skipped = {"HookRegistry", "HookRouter", "HyperGoModuleEntry"}
    users = {f: [u for u in code if u != f and u.stem not in skipped and names[f] & words[u]] for f in code}
    changed = True
    while changed:
        changed = False
        for file in code:
            # What a strategy is listed for is all there is to it.
            if file.stem in where:
                continue
            now = result[file].union(*(result[u] for u in users[file]))
            changed |= now != result[file]
            result[file] = now
    for packages in result.values():
        if packages & {SYSTEM_UI, PLUGIN}:
            packages |= {SYSTEM_UI, PLUGIN}
    return result


# The system.

def uleb(data, at):
    value = shift = 0
    while True:
        byte = data[at]
        at += 1
        value |= (byte & 0x7F) << shift
        if byte < 0x80:
            return value, at
        shift += 7


def dex(data, base, wanted, classes):
    """Adds {class: (what it extends, [its methods], [its fields])}, with only the members that are [wanted]."""
    head = struct.unpack_from("<20I", data, base + 0x20)
    # From version 41 on several share what the offsets count from.
    base = 0 if data[base + 4:base + 7] >= b"041" else base
    (strings, strings_at), (types, types_at) = head[6:8], head[8:10]
    (fields, fields_at), (methods, methods_at), (defs, defs_at) = head[12:14], head[14:16], head[16:18]
    texts = []
    for at in struct.unpack_from(f"<{strings}I", data, base + strings_at):
        _, at = uleb(data, base + at)
        texts.append(data[at:data.index(b"\0", at)].decode("utf-8", "replace"))
    names = [texts[i] for i in struct.unpack_from(f"<{types}I", data, base + types_at)]
    plain = [n[1:-1].replace("/", ".") if n[0] == "L" else n for n in names]
    asked = {i for i, text in enumerate(texts) if text in wanted or "$" in text and R8.sub("", text) in wanted}

    def members(count, start):
        """{index: name} of the wanted ones, and the classes they are said to be in."""
        found, owners = {}, set()
        for i, (owner, _, name) in enumerate(struct.iter_unpack("<HHI", data[base + start:base + start + 8 * count])):
            if name in asked:
                found[i] = texts[name]
                owners.add(owner)
        return found, owners

    (field_names, with_fields), (method_names, with_methods) = members(fields, fields_at), members(methods, methods_at)
    for i in range(defs):
        index, _, parent, interfaces, _, _, body, _ = struct.unpack_from("<8I", data, base + defs_at + 32 * i)
        parents = [plain[parent]] if parent != 0xFFFFFFFF else []
        if interfaces:
            count = struct.unpack_from("<I", data, base + interfaces)[0]
            parents += [plain[t] for t in struct.unpack_from(f"<{count}H", data, base + interfaces + 4)]
        own = ([], [])
        if body and (index in with_fields or index in with_methods):
            at, counts = base + body, []
            for _ in range(4):
                count, at = uleb(data, at)
                counts.append(count)
            for part, count in enumerate(counts):
                member = 0
                for _ in range(count):
                    step, at = uleb(data, at)
                    _, at = uleb(data, at)
                    if part > 1:
                        _, at = uleb(data, at)
                    member += step
                    name = (method_names if part > 1 else field_names).get(member)
                    if name:
                        own[0 if part > 1 else 1].append(name)
        classes.setdefault(plain[index], (parents, *own))


def resources(data):
    """Every name in a resources.arsc, whatever it is the name of."""
    found = set()
    at = struct.unpack_from("<H", data, 2)[0]
    while at + 8 <= len(data):
        kind, _, size = struct.unpack_from("<HHI", data, at)
        if kind == 0x0200:
            pool = at + struct.unpack_from("<I", data, at + 276)[0]
            count, _, flags, start = struct.unpack_from("<4I", data, pool + 8)
            for offset in struct.unpack_from(f"<{count}I", data, pool + 28):
                text = pool + start + offset
                if flags & 0x100:
                    # The length in characters and then in bytes, each of one or two bytes.
                    text += 2 if data[text] & 0x80 else 1
                    length = data[text]
                    text += 1
                    if length & 0x80:
                        length = (length & 0x7F) << 8 | data[text]
                        text += 1
                    found.add(data[text:text + length].decode("utf-8", "replace"))
                else:
                    length = struct.unpack_from("<H", data, text)[0]
                    found.add(data[text + 2:text + 2 + 2 * length].decode("utf-16-le", "replace"))
        at += max(size, 8)
    return found


def read(job):
    """What an apk or a jar has of what is [wanted]."""
    path, wanted = job
    classes, names, ends = {}, set(), defaultdict(list)
    with zipfile.ZipFile(path) as archive:
        for entry in sorted(archive.namelist()):
            if re.fullmatch(r"classes\d*\.dex", entry):
                data, at = archive.read(entry), 0
                while data[at:at + 4] == b"dex\n":
                    dex(data, at, wanted, classes)
                    at += struct.unpack_from("<I", data, at + 0x20)[0]
            elif entry == "resources.arsc":
                names = resources(archive.read(entry)) & wanted
    for name in classes:
        if name.rsplit(".", 1)[-1] in wanted:
            ends[name.rsplit(".", 1)[-1]].append(name)
    # The members of all classes together, for when nobody can tell which class it is about.
    members = [{n for e in classes.values() for one in e[i] for n in (one, R8.sub("", one))} for i in (1, 2)]
    return path, classes, names, ends, members


class System:
    """The archived files. One version of HyperOS may have several versions of an app."""

    def __init__(self, index, wanted):
        self.versions = sorted({e["system"] for e in index["system"]}, key=lambda v: [int(n) for n in re.findall(r"\d+", v)])
        self.files = {(package, e["system"]): sorted(f for f in (STORE / e["folder"]).iterdir() if f.suffix in (".apk", ".jar"))
                      for package in index for e in index[package]}
        with ProcessPoolExecutor(5) as pool:
            self.content = {p: rest for p, *rest in pool.map(read, [(f, wanted) for files in self.files.values() for f in files])}
        self.kept = {}

    def of(self, packages, version):
        """The files that code in [packages] can see, and whether the archive has all of its own."""
        key = (frozenset(packages), version)
        if key not in self.kept:
            system, shared = self.files[("system", version)], []
            for file in system:
                if file.name not in SERVICES and file.name != SHELL:
                    shared.append(file)
                elif "system" in packages and file.name in SERVICES or SYSTEM_UI in packages and file.name == SHELL:
                    shared.append(file)
            own = [self.files.get((p, version)) for p in packages if p != "system"]
            there = {f.name for f in system}
            complete = all(own) and all(jar in there for package, jar in NEEDED.items() if package in packages)
            self.kept[key] = [f for files in own if files for f in files] + shared, complete
        return self.kept[key]

    def owner(self, name, files):
        """A class by its name, or by the end of it when the code puts the rest in front by itself."""
        for file in files:
            if name in self.content[file][0]:
                return name
        return next((c for f in files for c in self.content[f][2].get(name.rsplit(".", 1)[-1], ()) if c.endswith("." + name)), None)

    def has(self, kind, name, files, owner=None):
        content = [self.content[f] for f in files]
        if kind == "class":
            return self.owner(name, files) is not None
        if kind == "res":
            return any(name in c[1] for c in content)
        lists = {"method": (1,), "field": (2,), "member": (1, 2)}[kind]
        if owner is None:
            return any(name in c[3][i - 1] for c in content for i in lists)
        open_, seen = [self.owner(owner, files)], set()
        while open_:
            one = open_.pop()
            if one in seen:
                continue
            seen.add(one)
            entry = next((c[0][one] for c in content if one in c[0]), None)
            if entry and any(name in (n, R8.sub("", n)) for i in lists for n in entry[i]):
                return True
            open_ += entry[0] if entry else []
        return False


def exempt():
    """{(file, kind, name): why}"""
    rows = [line.split("\t") for line in EXEMPT.read_text(encoding="utf-8").splitlines() if line and line[0] != "#"]
    return {tuple(r[:3]): r[3] for r in rows}


def main():
    options = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    options.add_argument("--write", action="store_true")
    options.add_argument("--exempted", action="store_true", help="lists the names in exempt.txt that are missing as well")
    o = options.parse_args()
    if not INDEX.exists():
        sys.exit("No apps in _refs/apps. See archive.py.")
    code, rules, allowed = sources(), patterns(), exempt()
    found = {file: sorted(set(uses(text, rules)), key=lambda u: u[2]) for file, text in code.items()}
    wanted = {name for us in found.values() for _, name, _, _ in us}
    system = System(load(), wanted | {name.rsplit(".", 1)[-1] for name in wanted})
    runs, everything = scopes(code), {p for p, _ in system.files}
    known, unneeded, missing, unknown = {}, set(allowed), [], 0
    for file, text in code.items():
        around = variables(text) if found[file] else []
        packages = runs[file] or everything
        for kind, name, at, owner in found[file]:
            bound = next((c for w, v, c in reversed(around) if v == owner and w <= at), None) if owner else None
            state = {}
            for version in system.versions:
                files, complete = system.of(packages, version)
                if bound and not system.owner(bound, files):
                    bound = None
                has = system.has(kind, name, files, bound)
                # Some classes are only named to be opened in another app.
                if not has and kind == "class":
                    has = system.has(kind, name, system.of(everything, version)[0])
                state[version] = "" if has else None if complete else "?"
            key, lost = (file.name, kind, name), [v for v, s in state.items() if s is None]
            if set(state.values()) == {"?"}:
                lost = system.versions
            unknown += "?" in state.values()
            line = text.count("\n", 0, at) + 1
            if lost:
                unneeded.discard(key)
            if lost and (key not in allowed or o.exempted):
                missing.append(f"{file.relative_to(HOOKS).as_posix()}:{line}  {kind} {name}"
                               f"{f' of {bound}' if bound else ''}  not in {', '.join(lost)}")
            if key not in allowed:
                before = known.setdefault((kind, name), state)
                known[(kind, name)] = {v: max(before[v], s, key=("", "?", None).index) for v, s in state.items()}
    for line in missing:
        print("MISSING", line)
    for key in sorted(unneeded):
        print("NOT NEEDED in exempt.txt", *key)
    print(f"{len(known)} names, {', '.join(system.versions)}: {len(missing)} missing, {len(allowed)} exempt, "
          f"{unknown} times something is not archived")
    if o.write:
        groups = defaultdict(list)
        for (kind, name), state in known.items():
            there = " ".join(v + s for v, s in state.items() if s is not None)
            if there and set(state.values()) != {"?"}:
                groups[(kind, there)].append(name)
        lines = ["# Written by tools/compat/names.py --write. With a ? it was not found, but not all that could have it is archived.",
                 "# versions " + " ".join(system.versions)]
        for (kind, there), names in sorted(groups.items()):
            lines += [f"[{kind} {there}]", *sorted(names)]
        LIST.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    sys.exit(1 if missing or unneeded else 0)


if __name__ == "__main__":
    main()
