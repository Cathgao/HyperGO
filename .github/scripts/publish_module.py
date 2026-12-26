"""Publish a verified HyperGO APK to the LSPosed repository using the GitHub CLI."""

import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import time
from urllib.parse import quote


APK_TYPE = "application/vnd.android.package-archive"


def api(path, **fields):
    args = ["gh", "api", path]
    for key, value in fields.items():
        args.extend(["-f", f"{key}={value}"])
    return json.loads(subprocess.check_output(args))


def releases(repo):
    # Match the order and media type filter used by the LSPosed indexer. /latest
    # can return the right version while the release list still starts with an old one.
    pages = subprocess.check_output([
        "gh", "api", "--paginate", "--slurp", "-H", "Accept: application/vnd.github.html+json",
        f"repos/{repo}/releases?per_page=100&page=1",
    ])
    return [release for page in json.loads(pages) for release in page]


def stable_tags(items):
    return [
        r["tag_name"] for r in items
        if not r["draft"] and not r["prerelease"] and re.fullmatch(r"[0-9]+-.+", r["tag_name"])
        and any(a["content_type"] == APK_TYPE for a in r["assets"])
    ]


def version_code(tag):
    return int(tag.split("-", 1)[0])


def prepare_tag(repo, tag, source, digest):
    # A tag on an unchanged README commit reuses that commit's date. Give each
    # version a distinct commit without touching the module repository's main branch.
    message = f"Release {tag}\n\nSource: {source}\nAPK SHA-256: {digest}"
    ref = f"refs/tags/{tag}"
    refs = api(f"repos/{repo}/git/matching-refs/tags/{quote(tag, safe='')}")
    for found in refs:
        if found["ref"] == ref:
            # A previous run may have created the tag but failed before publication.
            sha = found["object"]["sha"]
            if api(f"repos/{repo}/git/commits/{sha}")["message"].strip() != message:
                raise SystemExit(f"::error::Refusing to replace existing tag {tag}")
            return sha
    base = api(f"repos/{repo}/commits/main")
    commit = api(
        f"repos/{repo}/git/commits",
        message=message,
        tree=base["commit"]["tree"]["sha"],
        **{"parents[]": base["sha"]},
    )
    api(f"repos/{repo}/git/refs", ref=ref, sha=commit["sha"])
    return commit["sha"]


def verify(items, tag, filename, digest):
    tags = stable_tags(items)
    if tag not in tags:
        return f"{tag} is missing a published, stable APK"
    release = next(r for r in items if r["tag_name"] == tag)
    if not any(
        a["name"] == filename and a["content_type"] == APK_TYPE and a.get("digest") == f"sha256:{digest}"
        for a in release["assets"]
    ):
        return f"The APK for {tag} does not match the source release"
    newest = max(tags, key=version_code)
    if tags[0] != newest:
        return f"LSPosed would pick {tags[0]} instead of {newest}"
    return None


def publish(repo, tag, name, source, apk):
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    items = releases(repo)
    if any(r["tag_name"] == tag for r in items):
        print(f"{tag} already exists. Checking the published asset and ordering.")
    else:
        if any(version_code(t) >= version_code(tag) for t in stable_tags(items)):
            raise SystemExit(f"::error::Refusing to promote an older or duplicate version: {tag}")
        target = prepare_tag(repo, tag, source, digest)
        subprocess.run([
            "gh", "release", "create", tag, str(apk), "--repo", repo, "--verify-tag",
            "--target", target, "--title", name, "--notes-file", "notes.md", "--latest",
        ], check=True)
        items = releases(repo)

    # Allow GitHub a short propagation window after uploading assets.
    for attempt in range(6):
        if attempt:
            time.sleep(10)
            items = releases(repo)
        error = verify(items, tag, apk.name, digest)
        if not error:
            first = stable_tags(items)[0]
            print(f"::notice::Verified {repo}@{tag}. First stable APK: {first}")
            return first
    raise SystemExit(f"::error::{error}")


if __name__ == "__main__":
    latest = publish(
        os.environ["MODULES_REPO"], os.environ["MODULE_TAG"], os.environ["NAME"],
        f"{os.environ['GITHUB_REPOSITORY']}@{os.environ['SOURCE_SHA']}",
        Path("dist") / os.environ["APK"],
    )
    if "GITHUB_OUTPUT" in os.environ:
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
            print(f"latest={latest}", file=output)
