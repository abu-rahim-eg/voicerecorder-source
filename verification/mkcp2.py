#!/usr/bin/env python3
"""Stage packager for the Studio Pro source backup.

Method, as agreed on 8 December: diff the whole tree against the previous stage, never a list of
recently touched files. Write a whole-tree manifest with a SHA-256 per path, a delta zip holding every
added or changed file plus DELETED.txt, and a per-stage details file with the change list, the counts,
the size in MB and the hashes.

  mkcp2.py <commit> <label> [previous-manifest.json]     package a stage
  mkcp2.py --verify                                      check the chain in /downloads only

Run it from the repository root, or set VR_REPO to the repository and VR_DOWNLOADS to the folder
the stage files are written to (default /downloads).
"""
import glob
import hashlib
import json
import os
import re
import subprocess
import sys
import zipfile

REPO = os.environ.get("VR_REPO") or os.getcwd()
DOWNLOADS = os.environ.get("VR_DOWNLOADS") or "/downloads"


MANIFEST_NAME = "SOURCE-SHA256.json"
CACHE_MARKERS = ("__pycache__/", ".pyc", ".pyo", ".cxx/", ".gradle/", "/build/", ".idea/", ".DS_Store")


def cache_paths(tree):
    return sorted(p for p in tree if p == MANIFEST_NAME or any(m in ("/" + p) for m in CACHE_MARKERS))


def tree_of(commit):
    names = subprocess.run(["git", "-C", REPO, "ls-tree", "-r", "-z", "--name-only", commit],
                           capture_output=True, check=True).stdout.split(b"\0")
    tree = {}
    for raw in names:
        if not raw:
            continue
        path = raw.decode("utf-8", "surrogateescape")
        data = subprocess.run(["git", "-C", REPO, "show", f"{commit}:{path}"],
                              capture_output=True, check=True).stdout
        tree[path] = hashlib.sha256(data).hexdigest()
    return dict(sorted(tree.items()))


def blob(commit, path):
    return subprocess.run(["git", "-C", REPO, "show", f"{commit}:{path}"],
                          capture_output=True, check=True).stdout


def manifest_bytes(tree):
    return json.dumps(tree, indent=0, ensure_ascii=False).encode("utf-8")


def manifest_for(label):
    files = glob.glob(f"{DOWNLOADS}/VoiceRecorder-{label}-SOURCE-SHA256-*.json")
    return sorted(files)[-1] if files else None


def newest_manifest(label):
    """The manifest of the stage immediately before this one, found by its number, never by modification
    time: a stale file with a newer date must not become the predecessor of a stage."""
    m = re.match(r"en(\d+)$", label)
    if not m:
        return None
    return manifest_for("en" + str(int(m.group(1)) - 1))


def stage_number(label):
    m = re.match(r"en(\d+)$", label)
    return int(m.group(1)) if m else None


def package(commit, label, prev_path):
    tree = tree_of(commit)
    # The manifest is an artefact, never part of the tree it describes, and build caches are never source.
    for path in [p for p in tree if p == MANIFEST_NAME]:
        del tree[path]
    caches = cache_paths(tree)
    if caches:
        raise SystemExit("Refusing to package build caches: " + ", ".join(caches[:10]))
    manifest = manifest_bytes(tree)
    tag = hashlib.sha256(manifest).hexdigest()[:8]
    out_json = f"{DOWNLOADS}/VoiceRecorder-{label}-SOURCE-SHA256-{tag}.json"
    open(out_json, "wb").write(manifest)

    prev = {}
    prev_name = "none (first stage)"
    if prev_path:
        prev = json.load(open(prev_path))
        prev_name = os.path.basename(prev_path)

    added = sorted(p for p in tree if p not in prev)
    modified = sorted(p for p in tree if p in prev and prev[p] != tree[p])
    deleted = sorted(p for p in prev if p not in tree)
    changed = added + modified

    stage = "/tmp/cp-stage"
    subprocess.run(["rm", "-rf", stage], check=True)
    for path in changed:
        dest = os.path.join(stage, path)
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        open(dest, "wb").write(blob(commit, path))
    if deleted:
        open(os.path.join(stage, "DELETED.txt"), "w", encoding="utf-8").write("\n".join(deleted) + "\n")
    open(os.path.join(stage, "SOURCE-SHA256.json"), "wb").write(manifest)

    payload = sorted(os.path.join(dp, f) for dp, _, fs in os.walk(stage) for f in fs)
    buf = b"".join(open(p, "rb").read() for p in payload)
    zip_tag = hashlib.sha256(buf).hexdigest()[:8]
    out_zip = f"{DOWNLOADS}/VoiceRecorder-{label}-delta-{zip_tag}.zip"
    with zipfile.ZipFile(out_zip, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for p in payload:
            z.write(p, os.path.relpath(p, stage))

    # Self-check before anything is reported: every changed path must be in the delta with the hash the
    # manifest gives it, and every deletion must be recorded, or a rebuild from the deltas cannot reach this stage.
    with zipfile.ZipFile(out_zip) as check:
        shipped = {n for n in check.namelist() if not n.endswith("/")}
        for path in changed:
            if path not in shipped:
                raise SystemExit(f"{label}: the delta is missing {path}")
            if hashlib.sha256(check.read(path)).hexdigest() != tree[path]:
                raise SystemExit(f"{label}: {path} in the delta does not match the manifest")
        recorded = set()
        if "DELETED.txt" in shipped:
            recorded = {line.strip() for line in check.read("DELETED.txt").decode("utf-8").splitlines() if line.strip()}
        missing = sorted(set(deleted) - recorded)
        if missing:
            raise SystemExit(f"{label}: deletions not recorded: " + ", ".join(missing))
    zip_bytes = open(out_zip, "rb").read()
    zip_sha = hashlib.sha256(zip_bytes).hexdigest()
    commit_full = subprocess.run(["git", "-C", REPO, "rev-parse", commit],
                                 capture_output=True, check=True, text=True).stdout.strip()

    lines = [
        f"Stage {label}",
        f"Commit {commit_full}",
        f"Built {subprocess.run(['date', '-u', '+%Y-%m-%d %H:%M UTC'], capture_output=True, text=True).stdout.strip()}",
        "",
        "Method: the whole tree at this commit is compared with the whole tree of the previous stage.",
        "Nothing is selected by modification time. Every path in the tree carries a SHA-256.",
        "The manifest itself is kept beside the tree and is not one of its paths; build caches are refused.",
        "",
        f"Previous stage manifest: {prev_name}",
        f"Files in this stage's tree: {len(tree)}",
        f"Added: {len(added)}  Modified: {len(modified)}  Deleted: {len(deleted)}",
        "",
        f"Delta zip: {os.path.basename(out_zip)}",
        f"Delta size: {len(zip_bytes)/1048576:.2f} MB ({len(zip_bytes)} bytes)",
        f"Delta SHA-256: {zip_sha}",
        f"Manifest: {os.path.basename(out_json)}",
        f"Manifest size: {os.path.getsize(out_json)} bytes",
        f"Manifest SHA-256: {hashlib.sha256(manifest).hexdigest()}",
        "",
        "Changed paths, with the SHA-256 of each file in this stage:",
    ]
    for p in added:
        lines.append(f"  added    {p}  {tree[p][:16]}")
    for p in modified:
        lines.append(f"  modified {p}  {tree[p][:16]}  (was {prev[p][:16]})")
    for p in deleted:
        lines.append(f"  deleted  {p}")
    if not (added or modified or deleted):
        lines.append("  nothing changed")
    out_txt = f"{DOWNLOADS}/VoiceRecorder-{label}-DETAILS-{zip_tag}.txt"
    open(out_txt, "w", encoding="utf-8").write("\n".join(lines) + "\n")

    print(f"stage {label}: {len(tree)} files, {len(added)} added, {len(modified)} modified, "
          f"{len(deleted)} deleted")
    print(f"manifest {out_json}")
    print(f"delta    {out_zip}  {len(zip_bytes)/1048576:.2f} MB  sha256 {zip_sha}")
    print(f"details  {out_txt}")
    return out_zip


def verify():
    """Check, for every stage on disk, that its embedded manifest is the standalone manifest of the
    same stage and that its file list is exactly the difference from the previous stage."""
    problems = []
    def num(path):
        m = re.search(r"VoiceRecorder-en(\d+)-delta", path)
        return int(m.group(1)) if m else 0
    zips = sorted([p for p in glob.glob(f"{DOWNLOADS}/VoiceRecorder-en*-delta-*.zip") if num(p)],
                  key=num)
    seen = {}
    for z in zips:
        label = "en" + re.search(r"VoiceRecorder-en(\d+)-delta", z).group(1)
        with zipfile.ZipFile(z) as zf:
            names = zf.namelist()
            if "SOURCE-SHA256.json" not in names:
                problems.append(f"{label}: delta has no embedded manifest")
                continue
            embedded = zf.read("SOURCE-SHA256.json")
        manifest_files = glob.glob(f"{DOWNLOADS}/VoiceRecorder-{label}-SOURCE-SHA256-*.json")
        if not manifest_files:
            problems.append(f"{label}: no standalone manifest on disk")
            continue
        standalone = open(sorted(manifest_files)[-1], "rb").read()
        if embedded != standalone:
            problems.append(f"{label}: embedded manifest differs from the standalone one")
        seen.setdefault(label, json.loads(standalone))
        listed = {n for n in names if n not in ("SOURCE-SHA256.json", "DELETED.txt")}
        print(f"{label}: {len(json.loads(standalone))} files in tree, {len(listed)} in the delta")

    order = sorted(seen, key=lambda l: stage_number(l) or 0)
    for prev_label, label in zip(order, order[1:]):
        prev, cur = seen[prev_label], seen[label]
        z = glob.glob(f"{DOWNLOADS}/VoiceRecorder-{label}-delta-*.zip")[0]
        with zipfile.ZipFile(z) as zf:
            listed = {n for n in zf.namelist() if n not in ("SOURCE-SHA256.json", "DELETED.txt")}
        expected = {p for p in cur if prev.get(p) != cur[p]}
        if listed != expected:
            missing = sorted(expected - listed)[:4]
            extra = sorted(listed - expected)[:4]
            problems.append(f"{label}: delta does not match the difference from {prev_label}"
                            f" (missing {missing}, extra {extra})")
    if problems:
        print("\nPROBLEMS")
        for p in problems:
            print(" -", p)
    else:
        print("\nchain consistent: every delta is the whole-tree difference from the stage before it")
    return problems


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--verify":
        sys.exit(1 if verify() else 0)
    commit, label = sys.argv[1], sys.argv[2]
    prev = sys.argv[3] if len(sys.argv) > 3 else newest_manifest(label)
    if prev is None:
        raise SystemExit(f'no manifest for the stage before {label}; name it as the third argument')
    package(commit, label, prev)
