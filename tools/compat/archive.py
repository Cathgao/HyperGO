"""Keeps the versions of the apps that HyperGO hooks, so that check.py can go through all of them.

    python tools/compat/archive.py                  takes every app HyperGO hooks from the connected phone
    python tools/compat/archive.py --from FOLDER --system OS4.0.6     takes them from a folder instead
    The jars of the system can be added later in the same way, to a system that is there already.

They go into _refs/apps, which is not part of the repository: the apps belong to Xiaomi. An app is only kept if its code
is not there yet. It goes by its own version, as HyperOS updates apps by themselves. Apps that belong to the system keep
their version while the code changes; the version of the system stands behind it then.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
STORE = ROOT / "_refs" / "apps"
INDEX = STORE / "index.json"
REGISTRY = ROOT / "app/src/main/java/com/eggfine/hypergo/hook/HookRegistry.kt"
SYSTEM = ("services.jar", "miui-services.jar", "miui-framework.jar", "framework.jar")
JARS = ("/system/framework/framework.jar", "/system/framework/services.jar", "/system_ext/framework/miui-services.jar",
        "/system_ext/framework/miui-framework.jar")
# Kept beside those for names.py. A system is known by the code of the four above alone, so it can get these later on.
MORE = ("/system_ext/framework/Miui-WindowManager-Shell.jar", "/system/framework/telephony-common.jar",
        "/system_ext/framework/miui-telephony-common.jar", "/system_ext/framework/xiaomi-telephony-common.jar")


def sdk(tool):
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not home:
        text = (ROOT / "local.properties").read_text(encoding="utf-8")
        home = re.search(r"^sdk\.dir=(.*)$", text, re.M)[1].replace("\\:", ":").replace("\\\\", "/")
    found = sorted(Path(home).glob("build-tools/*/" + tool)) + sorted(Path(home).glob("platform-tools/" + tool))
    return str(found[-1])


def code(path):
    """The same for two files with the same code."""
    digest = hashlib.sha1()
    with zipfile.ZipFile(path) as archive:
        for name in sorted(n for n in archive.namelist() if re.fullmatch(r"classes\d*\.dex", n)):
            digest.update(archive.read(name))
    return digest.hexdigest()


def version(path):
    out = subprocess.run([sdk("aapt2.exe" if os.name == "nt" else "aapt2"), "dump", "badging", str(path)],
                         capture_output=True, encoding="utf-8", errors="replace").stdout
    return re.search(r"versionName='([^']*)'", out)[1].strip() or "?"


def load():
    return json.loads(INDEX.read_text(encoding="utf-8")) if INDEX.exists() else {}


def save(index):
    STORE.mkdir(parents=True, exist_ok=True)
    INDEX.write_text(json.dumps(index, indent=1, sort_keys=True), encoding="utf-8")


def keep(file, target):
    try:
        os.link(file, target)
    except OSError:
        shutil.copyfile(file, target)


def add(index, package, files, system, more=""):
    """[files] are one apk, or the jars of the system itself. Says what became of them."""
    known = index.setdefault(package, [])
    digest = hashlib.sha1("".join(code(f) for f in files).encode()).hexdigest()
    if any(k["code"] == digest for k in known):
        if package != "system":
            return "known"
        digest = hashlib.sha1((digest + more).encode()).hexdigest()
    label = system if package == "system" else version(files[0])
    for other in known:
        if other["label"] == label:
            other["label"] = f"{label} {other['system']}"
    if any(k["label"].startswith(label + " OS") for k in known):
        label = f"{label} {system}"
    folder = STORE / package / digest[:12]
    folder.mkdir(parents=True, exist_ok=True)
    for file in files:
        keep(file, folder / (Path(file).name if package == "system" else "base.apk"))
    known.append({"label": label, "system": system, "code": digest, "folder": folder.relative_to(STORE).as_posix()})
    return "new: " + label


def add_system(index, folder, system):
    """The jars of the system itself in [folder]. Without all of [SYSTEM], they only add to a system that is there already."""
    known = index.setdefault("system", [])
    own = [folder / j for j in SYSTEM if (folder / j).exists()]
    more = {f.name: code(f) for f in (folder / j.rsplit("/", 1)[1] for j in MORE) if f.exists()}

    def same(entry):
        return all(code(STORE / entry["folder"] / f.name) == code(f) for f in own) if own else entry["system"] == system

    # The four can be the same while one of the others is not. That is another system then.
    entry = next((k for k in known if same(k) and all(k.get("more", {}).get(n, c) == c for n, c in more.items())), None)
    said = "known"
    if entry is None:
        if len(own) < len(SYSTEM):
            return "nothing to add this to, " + ", ".join(SYSTEM) + " are needed as well"
        said = add(index, "system", own, system, "".join(sorted(more.values())))
        entry = known[-1]
    new = [n for n in more if n not in entry.get("more", {})]
    for name in new:
        keep(folder / name, STORE / entry["folder"] / name)
    if new:
        entry["more"] = {**entry.get("more", {}), **more}
        said += ", with " + ", ".join(new)
    return said


def packages():
    text = REGISTRY.read_text(encoding="utf-8")
    return re.findall(r'^\s+"([a-z][\w.]+)" ->', text, re.M)


def main():
    options = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    options.add_argument("--serial", help="which phone, if there are several")
    options.add_argument("--from", dest="folder", help="a folder with <package>.apk and the jars")
    options.add_argument("--system", help="the version of HyperOS they come from, like OS4.0.6")
    options.add_argument("packages", nargs="*", help="only these apps")
    o = options.parse_args()
    index = load()
    wanted = o.packages or packages()
    if o.folder:
        folder = Path(o.folder)
        for package in wanted:
            if (folder / f"{package}.apk").exists():
                print(package, add(index, package, [folder / f"{package}.apk"], o.system))
        if not o.packages and any((folder / j.rsplit("/", 1)[1]).exists() for j in JARS + MORE):
            print("system", add_system(index, folder, o.system))
    else:
        adb = [sdk("adb.exe" if os.name == "nt" else "adb")] + (["-s", o.serial] if o.serial else [])

        def shell(*command):
            return subprocess.run([*adb, "shell", *command], capture_output=True, encoding="utf-8", stdin=subprocess.DEVNULL).stdout.strip()

        system = o.system or ".".join(shell("getprop", "ro.mi.os.version.incremental").split(".")[:3])
        if not system.startswith("OS"):
            sys.exit("No phone with HyperOS")
        with tempfile.TemporaryDirectory() as temp:
            def pull(path, name):
                subprocess.run([*adb, "pull", path, str(Path(temp) / name)], capture_output=True, check=True)
                return Path(temp) / name

            for package in wanted:
                path = shell("pm", "path", package).splitlines()
                if path:
                    print(package, add(index, package, [pull(path[0].removeprefix("package:"), f"{package}.apk")], system), flush=True)
                    save(index)
            if not o.packages:
                for jar in JARS:
                    pull(jar, jar.rsplit("/", 1)[1])
                for jar in MORE:
                    # Not every phone has all of these.
                    if shell("ls", jar) == jar:
                        pull(jar, jar.rsplit("/", 1)[1])
                print("system", add_system(index, Path(temp), system))
    save(index)


if __name__ == "__main__":
    main()
