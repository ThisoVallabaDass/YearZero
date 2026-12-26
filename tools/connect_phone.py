"""Check the OPPO's ADB connection in the interactive Windows user's session."""
from datetime import datetime
from pathlib import Path
import os
import re
import subprocess
import sys
import time


ROOT = Path(__file__).resolve().parents[1]
ADB = ROOT.parent / "toolchain" / "android-sdk" / "platform-tools" / "adb.exe"
REPORT = ROOT / "build" / "phone-connection.txt"


def status(message):
    print(message, flush=True)
    try:
        REPORT.parent.mkdir(exist_ok=True)
        with REPORT.open("a", encoding="utf-8") as output:
            output.write(f"{datetime.now().isoformat(timespec='seconds')} {message}\n")
    except OSError:
        print("Could not save the connection report.")


def run(*args, timeout=12):
    return subprocess.run(args, capture_output=True, text=True, errors="replace",
                          stdin=subprocess.DEVNULL, timeout=timeout)


def usb_serial(output):
    # Windows lists this OPPO as a WinUSB device in charging mode. Do not change USB mode.
    devices = set(re.findall(r"(?im)USB\\VID_22D9&PID_[0-9A-F]{4}\\([A-Z0-9_-]+)\s*$", output))
    if len(devices) != 1:
        raise RuntimeError(f"Windows found {len(devices)} OPPO USB devices. Connect just the intended phone.")
    return devices.pop()


def adb_state(devices, serial):
    for line in devices.splitlines():
        parts = line.split()
        if len(parts) >= 2 and parts[0].casefold() == serial.casefold():
            return parts[1], parts[0]
    return "missing", serial


def check():
    if not ADB.is_file():
        raise RuntimeError(f"Android platform-tools missing at {ADB}")
    scan = run(Path(os.environ["SystemRoot"]) / "System32" / "pnputil.exe",
               "/enum-devices", "/connected", "/class", "USBDevice")
    if scan.returncode or "vid_22d9" not in scan.stdout.lower():
        scan = run(Path(os.environ["SystemRoot"]) / "System32" / "pnputil.exe",
                   "/enum-devices", "/connected")
    if scan.returncode:
        raise RuntimeError("Windows could not list USB devices.")
    target = usb_serial(scan.stdout)
    status("Windows sees your OPPO over USB. Checking ADB...")
    # Reuse the desktop's standard server where possible. Never stop other ADB sessions.
    for port in ("5037", "5038"):
        adb = [ADB, "-P", port]
        try:
            listing = run(*adb, "devices", "-l", timeout=15)
        except subprocess.TimeoutExpired:
            status(f"ADB port {port} did not respond.")
            continue
        if listing.returncode:
            status(f"Could not reach the ADB server on port {port}.")
            continue
        deadline = time.monotonic() + 8
        previous = None
        while True:
            state, serial = adb_state(listing.stdout, target)
            if state == "device":
                model = run(*adb, "-s", serial, "shell", "getprop", "ro.product.model")
                if model.returncode or not model.stdout.strip():
                    raise RuntimeError("ADB saw the OPPO but could not verify shell access.")
                status(f"CONNECTED on port {port}. Android reported {model.stdout.strip()}.")
                app = run(*adb, "-s", serial, "shell", "pm", "path", "com.yearzero.app")
                if app.returncode == 0 and "package:" in app.stdout:
                    status("YearZero is installed. Connection verified.")
                else:
                    status("Could not confirm a YearZero installation for the current user.")
                return 0
            if state == "unauthorized" and previous != state:
                status("Approve 'Allow USB debugging?' on your OPPO. Waiting up to 90 seconds.")
                deadline = time.monotonic() + 90
            elif state == "offline" and previous != state:
                status("The phone is offline. Waiting for the USB handshake.")
            if time.monotonic() >= deadline:
                if state != "missing":
                    raise RuntimeError(f"The OPPO reported {state} on port {port}.")
                status(f"ADB on port {port} could not see the OPPO.")
                break
            previous = state
            time.sleep(1)
            listing = run(*adb, "devices", "-l")
            if listing.returncode:
                break
    raise RuntimeError("Windows sees the OPPO but neither ADB server connected to it.")


if __name__ == "__main__":
    status("Starting YearZero USB check. No installation, reset or settings changes.")
    try:
        sys.exit(check())
    except (RuntimeError, OSError, subprocess.TimeoutExpired) as error:
        status(f"Connection incomplete. {error}")
        sys.exit(1)
