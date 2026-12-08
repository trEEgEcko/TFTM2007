"""Collect missing HLSL shader requests from a phone, compile them, install them.

Run on Windows (needs the SDK d3dx9_31.dll, same as compile_shader_capture.py).
Put this file in tools/ and run from the repo root:

    python tools/shader_sync.py            # then launch the game and load the chapter

Loop: the game pauses up to 60 s on an unknown shader (dev wait marker), this
script pulls shader-request.bin, compiles it exactly, installs it into the app's
private shader-cache, and the game continues. Ctrl+C removes the marker.
"""
from __future__ import annotations
import argparse, hashlib, os, shutil, subprocess, sys, time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from compile_shader_capture import compile_request  # noqa: E402

PACKAGE = "io.github.transformers.recompiled.diagnostics"
GAME = "files/game"


class Device:
    def __init__(self, adb: str, serial: str | None, package: str):
        self.base = [adb] + (["-s", serial] if serial else [])
        self.package = package

    def run(self, *args: str, check=True) -> bytes:
        done = subprocess.run(self.base + list(args), capture_output=True)
        if check and done.returncode:
            raise RuntimeError(f"adb {' '.join(args)} failed: {done.stderr.decode(errors='replace').strip()}")
        return done.stdout

    def run_as(self, *args: str, check=True) -> bytes:
        return self.run("exec-out", "run-as", self.package, *args, check=check)

    def pull_request(self) -> bytes:
        # Empty bytes when the file does not exist yet.
        return self.run_as("cat", f"{GAME}/shader-request.bin", check=False)

    def set_marker(self, on: bool) -> None:
        path = f"{GAME}/shader-cache-wait"
        self.run_as("touch" if on else "rm", *(["-f"] if not on else []), path)

    def install(self, folder: Path) -> None:
        sha = folder.name
        tmp_remote = f"/data/local/tmp/{sha}"
        self.run("push", str(folder), tmp_remote)
        root = f"{GAME}/shader-cache"
        # Stage under a non-hash name (runtime ignores it), then rename: the
        # runtime never sees a half-copied entry.
        self.run_as("mkdir", "-p", root)
        self.run_as("rm", "-rf", f"{root}/.stage-{sha}")
        self.run_as("cp", "-r", tmp_remote, f"{root}/.stage-{sha}")
        self.run_as("mv", f"{root}/.stage-{sha}", f"{root}/{sha}")
        self.run("shell", "rm", "-rf", tmp_remote, check=False)


def find_adb(explicit: str | None) -> str:
    if explicit:
        return explicit
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if home:
        for name in ("adb.exe", "adb"):
            candidate = Path(home) / "platform-tools" / name
            if candidate.exists():
                return str(candidate)
    found = shutil.which("adb")
    if not found:
        raise SystemExit("adb not found: use --adb or set ANDROID_HOME")
    return found


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--adb")
    parser.add_argument("-s", "--serial")
    parser.add_argument("--package", default=PACKAGE)
    parser.add_argument("--out", type=Path, default=Path("work/shader-cache"))
    parser.add_argument("--interval", type=float, default=1.0)
    args = parser.parse_args()

    device = Device(find_adb(args.adb), args.serial, args.package)
    device.run("get-state")
    args.out.mkdir(parents=True, exist_ok=True)
    device.set_marker(True)
    print("Wait marker ON. Launch the game and load the chapter. Ctrl+C to stop.")
    seen: set[str] = set()
    added = 0
    try:
        while True:
            data = device.pull_request()
            sha = hashlib.sha256(data).hexdigest() if data else ""
            if data and sha not in seen:
                seen.add(sha)
                folder = args.out / sha
                try:
                    if not (folder / "shader.bin").exists():
                        summary = compile_request(data, args.out)
                        print(f"compiled {sha[:12]} {summary['profile']} {summary['shader_bytes']} bytes")
                    else:
                        print(f"already compiled {sha[:12]}")
                    device.install(folder)
                    added += 1
                    print(f"installed {sha[:12]} (total this session: {added})")
                except Exception as error:  # keep looping; report the exact failure
                    print(f"FAILED {sha[:12]}: {error}", file=sys.stderr)
            time.sleep(args.interval)
    except KeyboardInterrupt:
        pass
    finally:
        try:
            device.set_marker(False)
            print("Wait marker removed.")
        except Exception as error:
            print(f"Could not remove marker ({error}). Run: adb shell run-as {args.package} rm -f {GAME}/shader-cache-wait", file=sys.stderr)
    print(f"Done. New entries are in {args.out}. Rebuild the APK with --shader-cache {args.out} to ship them.")


if __name__ == "__main__":
    main()
