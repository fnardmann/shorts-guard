#!/usr/bin/env python3
"""Clean installation and setup for Shorts Guard 0.3.4 on your own TV."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shlex
import shutil
import subprocess
import sys
import time
import uuid
import zipfile

PACKAGE = "com.felix.shortsguard"
ROOT = Path(__file__).resolve().parents[1]


def run(args, *, binary=False, allow_failure=False):
    p = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if p.returncode and not allow_failure:
        raise RuntimeError(p.stderr.decode(errors="replace").strip() or p.stdout.decode(errors="replace").strip()
                           or f"Command failed: {shlex.join(args)}")
    return p.stdout if binary else p.stdout.decode(errors="replace")


def shell(prefix, *args, **kwargs):
    return run(prefix + ["shell", shlex.join(args)], **kwargs)


def device(serial):
    rows = run(["adb", "devices"]).splitlines()[1:]
    connected = [r.split()[0] for r in rows if len(r.split()) >= 2 and r.split()[1] == "device"]
    if serial:
        if serial not in connected:
            raise RuntimeError("Selected TV is not connected/authorized. Run devices and connect first.")
        return ["adb", "-s", serial]
    if len(connected) != 1:
        raise RuntimeError("Connect/authorize one TV, or select it with --serial ADDRESS:PORT.")
    return ["adb", "-s", connected[0]]


def parse_reply(output):
    if not re.search(r"Broadcast completed: result=0(?:\D|$)", output):
        raise RuntimeError(output.strip())
    m = re.search(r'data="(.*)"\s*$', output, re.S)
    if not m:
        raise RuntimeError("Missing structured reply. Did you install version 0.3.4?")
    return json.loads(m.group(1))


def control(prefix, command, *extras):
    output = shell(prefix, "am", "broadcast", "--include-stopped-packages", "-n", PACKAGE + "/.ControlReceiver",
                   "-a", PACKAGE + ".CONTROL", "--es", "command", command, *extras)
    return parse_reply(output)


def checked_apk(path):
    if not path.is_file():
        raise RuntimeError(f"APK missing: {path}")
    checksum = path.with_name(path.name + ".sha256")
    if not checksum.is_file():
        raise RuntimeError(f"Checksum missing: {checksum}")
    expected = checksum.read_text().split()[0]
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise RuntimeError("APK checksum does not match. Extract the download again.")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial")
    sub = p.add_subparsers(dest="command", required=True)
    for name in ("devices", "status", "observe", "block", "settings", "open", "uninstall"):
        sub.add_parser(name)
    connect = sub.add_parser("connect"); connect.add_argument("address")
    pair = sub.add_parser("pair"); pair.add_argument("address")
    for name in ("install", "fresh-install"):
        install = sub.add_parser(name)
        install.add_argument("--apk", type=Path, default=ROOT / "ShortsGuard-0.3.4.apk")
    check = sub.add_parser("check"); check.add_argument("label", choices=["short", "normal", "ad"])
    report = sub.add_parser("report"); report.add_argument("--output", type=Path, default=Path("shorts-guard-report.zip"))
    args = p.parse_args()
    if not shutil.which("adb"):
        p.error("Install ADB first: sudo apt install adb")
    if args.command == "devices":
        print(run(["adb", "devices", "-l"])); return
    if args.command in ("connect", "pair"):
        if not re.fullmatch(r"[A-Za-z0-9.\[\]:_-]+", args.address):
            p.error("Use the TV IP/hostname with its debugging port")
        if args.command == "pair":
            subprocess.run(["adb", "pair", args.address], check=True); return
        output = run(["adb", "connect", args.address]); print(output.strip())
        if not any(s in output.lower() for s in ("connected to", "already connected")):
            raise RuntimeError("Connection was not established. Check debugging and authorization on the TV.")
        return
    prefix = device(args.serial)
    if args.command in ("install", "fresh-install"):
        checked_apk(args.apk)
        sdk = shell(prefix, "getprop", "ro.build.version.sdk").strip()
        if not sdk.isdigit() or int(sdk) < 30:
            raise RuntimeError("This visual build requires Android TV 11 / API 30 or newer.")
        if args.command == "fresh-install":
            installed = shell(prefix, "pm", "path", PACKAGE, allow_failure=True)
            if "package:" in installed:
                output = run(prefix + ["uninstall", PACKAGE])
                if "Success" not in output: raise RuntimeError(output)
                print("Removed the old Shorts Guard app and its settings.")
        print(run(prefix + ["install", "--no-incremental", "-r", str(args.apk)]).strip())
        print(shell(prefix, "am", "start", "-n", PACKAGE + "/.MainActivity").strip())
        print("On the TV, enable Shorts Guard in Accessibility. Start in observation mode; follow START-HERE.md.")
    elif args.command == "settings":
        print(shell(prefix, "am", "start", "-a", "android.settings.ACCESSIBILITY_SETTINGS"))
    elif args.command == "open":
        print(shell(prefix, "am", "start", "-n", PACKAGE + "/.MainActivity"))
    elif args.command == "uninstall":
        print(run(prefix + ["uninstall", PACKAGE]))
    elif args.command == "check":
        result = control(prefix, "check", "--es", "label", args.label)
        print(json.dumps(result, ensure_ascii=False, indent=2))
        if not result.get("passed"):
            raise RuntimeError("Check failed. Blocking is paused. Keep the correct screen visible for 2 seconds and retry; if it still fails, run report.")
        if result.get("status", {}).get("checks", {}).get("ready"):
            print("Check passed. Blocking is paused; enable it with: python3 tools/tv.py block")
        else:
            print("Check passed. Blocking is paused; complete the remaining setup checks, then run: python3 tools/tv.py block")
    elif args.command == "report":
        token = uuid.uuid4().hex
        control(prefix, "report", "--es", "request_id", token)
        deadline = time.monotonic() + 15
        while time.monotonic() < deadline:
            raw = shell(prefix, "run-as", PACKAGE, "cat", "files/report.json", allow_failure=True)
            try:
                data = json.loads(raw)
            except ValueError:
                data = {}
            if data.get("requestId") == token:
                if data.get("error"): raise RuntimeError(data["error"])
                image = shell(prefix, "run-as", PACKAGE, "cat", "files/report.png", binary=True)
                if not image.startswith(b"\x89PNG\r\n\x1a\n"): raise RuntimeError("Report image is missing/invalid")
                args.output.parent.mkdir(parents=True, exist_ok=True)
                with zipfile.ZipFile(args.output, "w", zipfile.ZIP_DEFLATED) as out:
                    out.writestr("report.json", json.dumps(data, ensure_ascii=False, indent=2))
                    out.writestr("screen.png", image)
                print(f"Saved {args.output.resolve()}. Blocking is paused.")
                print("The report includes the actual detector frame. Review it for visible personal information before sharing.")
                return
            time.sleep(.4)
        raise RuntimeError("Report timed out. Keep YouTube visible and check service status.")
    else:
        print(json.dumps(control(prefix, args.command), ensure_ascii=False, indent=2))


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, OSError, ValueError, subprocess.CalledProcessError) as e:
        sys.exit(str(e))
