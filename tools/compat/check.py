"""Checks HyperGO against every version of every app in _refs/apps, without a phone that has them.

    python tools/compat/check.py            compares with what is written down, and says what is different
    python tools/compat/check.py --write    writes it down, in app/src/test/resources/compat

It needs a device or emulator to run on, which can have any Android, and a debug build of HyperGO. Nothing is installed.
Everything HyperGO can do is switched on and looks for its places in each app; each way in hook/compat is tried by itself.
What must never happen is that a version that worked loses something, so that is what --write refuses unless told --lose.
See docs/compat.md.
"""
import argparse
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from archive import INDEX, ROOT, STORE, load, sdk

APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
LEDGER = ROOT / "app/src/test/resources/compat"
WORK = ROOT / "_refs" / "work"
DEVICE = "/data/local/tmp/hypergo-compat"
WINDOWS = os.name == "nt"


def run(*command, **options):
    done = subprocess.run([str(c) for c in command], capture_output=True, encoding="utf-8", errors="replace",
                          stdin=subprocess.DEVNULL, **options)
    if done.returncode:
        sys.exit(f"{command[0]} failed:\n{done.stdout}\n{done.stderr}")
    return done.stdout


def gradle_file(pattern):
    homes = [os.environ.get("GRADLE_USER_HOME"), Path.home() / ".gradle"]
    for home in filter(None, homes):
        found = sorted(Path(home).glob("caches/" + pattern))
        if found:
            return found[-1]
    sys.exit(f"Not in the cache of Gradle: {pattern}. Build HyperGO once.")


def runner():
    """CompatRunner and the interfaces of libxposed, which come from LSPosed otherwise."""
    out = WORK / "runner.jar"
    source = Path(__file__).with_name("CompatRunner.java")
    if out.exists() and out.stat().st_mtime > source.stat().st_mtime:
        return out
    api = WORK / "api.jar"
    with zipfile.ZipFile(gradle_file("modules-*/files-*/io.github.libxposed/api/*/*/api-*.aar")) as aar:
        api.write_bytes(aar.read("classes.jar"))
    platform = sorted(Path(sdk("adb.exe" if WINDOWS else "adb")).parents[1].glob("platforms/android-*/android.jar"))[-1]
    java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else Path("")
    with tempfile.TemporaryDirectory() as temp:
        run(java / "javac", "-nowarn", "-source", "17", "-target", "17", "-encoding", "UTF-8",
            "-cp", os.pathsep.join(map(str, (platform, api))), "-d", temp, source)
        classes = Path(temp) / "classes.jar"
        with zipfile.ZipFile(classes, "w") as jar:
            for file in Path(temp).glob("*.class"):
                jar.write(file, file.name)
        d8 = Path(sdk("d8.bat" if WINDOWS else "d8")).parent / "lib" / "d8.jar"
        run(java / "java", "-cp", d8, "com.android.tools.r8.D8", "--lib", platform, "--min-api", "34", "--output", out, api, classes)
    return out


def slim(entry, package):
    """Only the code of an app, which is all that is needed."""
    files = []
    for source in sorted((STORE / entry["folder"]).iterdir()):
        # Those are for names.py. The apps bring what they need of it.
        if source.name in entry.get("more", {}):
            continue
        target = WORK / "code" / f"{entry['folder'].replace('/', '-')}-{source.name}"
        if not target.exists():
            target.parent.mkdir(parents=True, exist_ok=True)
            with zipfile.ZipFile(source) as archive, zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED, compresslevel=1) as out:
                for name in archive.namelist():
                    if re.fullmatch(r"classes\d*\.dex", name):
                        out.writestr(name, archive.read(name))
        files.append(target)
    return files


def has_code(files):
    with zipfile.ZipFile(files[0]) as archive:
        return bool(archive.namelist())


class Device:
    def __init__(self, serial):
        self.adb = [sdk("adb.exe" if WINDOWS else "adb")] + (["-s", serial] if serial else [])

    def shell(self, script, check=True):
        done = subprocess.run([*self.adb, "shell", script], capture_output=True, encoding="utf-8", errors="replace", stdin=subprocess.DEVNULL)
        if check and done.returncode:
            sys.exit(done.stdout + done.stderr)
        return done.stdout

    def push(self, files, folder):
        """Only what is not there yet. Code that can be written to is not loaded."""
        there = dict(l.split()[::-1] for l in self.shell(f"mkdir -p {folder}; cd {folder}; stat -c '%s %n' * 2>/dev/null; true").splitlines())
        for file in files:
            if there.get(file.name) != str(file.stat().st_size):
                self.shell(f"rm -f {folder}/{file.name}")
                run(*self.adb, "push", file, f"{folder}/{file.name}")
        self.shell(f"chmod -R a-w {folder}/*")


def collect(device, index):
    """{package: {version: [line]}}"""
    abi = device.shell("getprop ro.product.cpu.abi").strip()
    native = WORK / abi / "libdexkit.so"
    if not native.exists():
        native.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(gradle_file("modules-*/files-*/org.luckypray/dexkit/*/*/dexkit-*.aar")) as aar:
            native.write_bytes(aar.read(f"jni/{abi}/libdexkit.so"))
    device.push([native], f"{DEVICE}/lib")
    device.shell(f"rm -f {DEVICE}/bin/app-debug.apk")
    device.push([runner(), APK], f"{DEVICE}/bin")
    with ThreadPoolExecutor(6) as pool:
        code = dict(pool.map(lambda e: (e[1]["folder"], slim(e[1], e[0])), [(p, e) for p in index for e in index[p]]))
    device.push([f for files in code.values() for f in files], f"{DEVICE}/code")
    device.shell(f"rm -rf {DEVICE}/out; mkdir -p {DEVICE}/out")

    def one(job):
        package, entry = job
        files = code[entry["folder"]]
        if not has_code(files):
            return package, entry["label"], None
        # An app of any version runs on any version of the system. What it was found with will do.
        jars = code[next(s for s in index["system"] if s["system"] == entry["system"])["folder"]]
        # What the system of the device already has comes first, so these only fill the gaps.
        parent = [f for f in jars if f.name.endswith("framework.jar")]
        own = [f for f in files if f not in parent]
        if package == "miui.systemui.plugin":
            own += code[next(s for s in index["com.android.systemui"] if s["system"] == entry["system"])["folder"]]
        out = f"{DEVICE}/out/{package}-{entry['folder'][-12:]}.txt"
        path = ":".join(f"{DEVICE}/code/{f.name}" for f in own)
        said = device.shell(
            f"CLASSPATH={DEVICE}/bin/runner.jar:{DEVICE}/bin/app-debug.apk timeout 100 app_process -Xmx1g / CompatRunner "
            f"{DEVICE}/bin/app-debug.apk {DEVICE}/lib {out} {package} '{entry['label']}' {path} {':'.join(f'{DEVICE}/code/{f.name}' for f in parent)} 2>&1", check=False)
        lines = device.shell(f"cat {out} 2>/dev/null", check=False).splitlines()
        return package, entry["label"], lines or ["crash\t" + said.strip()[-600:].replace("\n", " | ")]

    result = {}
    with ThreadPoolExecutor(6) as pool:
        for package, label, lines in pool.map(one, [(p, e) for p in index for e in index[p]]):
            if lines is not None:
                result.setdefault(package, {})[label] = lines
    return result


def judge(found):
    """What is wrong by itself, and the ledger: {package: [line]}"""
    wrong, ledger = [], {}
    for package, versions in found.items():
        rows = ledger.setdefault(package, [])
        for version, lines in versions.items():
            where = f"{package} {version}"
            targets, ways = {}, {}
            for line in lines:
                part = line.split("\t")
                if part[0] == "crash":
                    wrong.append(f"{where}: {part[1]}")
                elif part[0] == "unlisted":
                    wrong.append(f"{where}: not among the versions of its AppTargets")
                elif part[0] == "target":
                    targets[part[1]] = part[2]
                elif part[0] == "way":
                    ways.setdefault(part[1], []).append(part[3:])
                elif part[1] == "failed":
                    wrong.append(f"{where}: {part[0]} {part[2]}")
                elif part[1] == "hook":
                    # Some ids end with an address in memory.
                    rows.append(("hook", version, re.sub(r"_\d{6,}$", "", part[2] if len(part) > 3 else ""), part[-1]))
            for key, found_by_target in sorted(targets.items()):
                needed = [w for w in ways[key] if w[1] == "true"]
                absent = [w for w in needed if w[0] == "ABSENT"]
                if absent:
                    rows.append(("absent", version, key, absent[0][2]))
                    if found_by_target != "-":
                        wrong.append(f"{where}: #{key} is said to be absent, but was found: {found_by_target}")
                    continue
                if not needed:
                    wrong.append(f"{where}: #{key} has no way for this version")
                for kind, _, what, member in needed:
                    if member == "-":
                        wrong.append(f"{where}: #{key} is not found by: {what}")
                    elif member != found_by_target:
                        wrong.append(f"{where}: #{key} is {found_by_target}, but {what} finds {member}")
                    rows.append(("way", version, key, what, member))
                if found_by_target == "-" and needed:
                    wrong.append(f"{where}: #{key} is not found")
    return wrong, {p: sorted(set("\t".join(r) for r in rows)) for p, rows in ledger.items()}


def main():
    options = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    options.add_argument("--serial", help="which device, if there are several")
    options.add_argument("--write", action="store_true")
    options.add_argument("--lose", action="store_true", help="lets --write go on although something is lost")
    options.add_argument("packages", nargs="*", help="only these apps")
    o = options.parse_args()
    if not INDEX.exists():
        sys.exit("No apps in _refs/apps. See archive.py.")
    WORK.mkdir(parents=True, exist_ok=True)
    index = load()
    kept = {p: v for p, v in index.items() if not o.packages or p in o.packages or p in ("system", "com.android.systemui")}
    wrong, ledger = judge(collect(Device(o.serial), kept))
    if o.packages:
        ledger = {p: l for p, l in ledger.items() if p in o.packages}
    lost = added = 0
    for package, lines in sorted(ledger.items()):
        file = LEDGER / f"{package}.txt"
        before = file.read_text(encoding="utf-8").splitlines() if file.exists() else []
        gone, new = set(before) - set(lines), set(lines) - set(before)
        # A hook or way that only goes by another name is not lost.
        kinds = {tuple(l.split("\t")[:3]) for l in lines}
        really = [l for l in gone if tuple(l.split("\t")[:3]) not in kinds]
        lost += len(really)
        added += len(new)
        for line in sorted(really):
            print("LOST", package, line.replace("\t", "  "))
        if not o.write:
            for line in sorted(gone - set(really)):
                print("was ", package, line.replace("\t", "  "))
            for line in sorted(new) if before else []:
                print("new ", package, line.replace("\t", "  "))
    for line in wrong:
        print("WRONG", line)
    versions = sum(len(v) for v in kept.values())
    print(f"{len(ledger)} apps, {versions} versions, {sum(map(len, ledger.values()))} lines: {len(wrong)} wrong, {lost} lost, {added} new")
    if o.write and (not lost or o.lose):
        LEDGER.mkdir(parents=True, exist_ok=True)
        for package, lines in ledger.items():
            (LEDGER / f"{package}.txt").write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    sys.exit(1 if wrong or lost else 0)


if __name__ == "__main__":
    main()
