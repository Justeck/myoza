"""Dump the UI hierarchy of an emulator and list visible/clickable nodes. Usage: python scripts/ui.py [serial]"""
import os, re, subprocess, sys
serial = sys.argv[1] if len(sys.argv) > 1 else "emulator-5554"
adb = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk", "platform-tools", "adb.exe")
subprocess.run([adb, "-s", serial, "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
x = subprocess.run([adb, "-s", serial, "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True, encoding="utf-8").stdout
for m in re.finditer(r"<node [^>]*>", x):
    n = m.group(0)
    g = lambda k: (re.search(k + r'="([^"]*)"', n) or [None, ""])[1]
    t, d, c, e, b = g("text"), g("content-desc"), g("clickable"), g("enabled"), g("bounds")
    if t or d or c == "true":
        nums = list(map(int, re.findall(r"\d+", b)))
        cx, cy = ((nums[0] + nums[2]) // 2, (nums[1] + nums[3]) // 2) if len(nums) == 4 else (0, 0)
        print(f"{t[:45]!r:48} {d[:28]!r:30} click={c[0]} en={e[0]} center=({cx},{cy})")
