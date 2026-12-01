"""Tiny UI driver for emulator QA (UI Automator dump + adb input).

Usage as a library:
    from drive import Dev
    d = Dev("emulator-5554"); d.tap_text("Start workout"); d.shot("name")
Or CLI: python scripts/drive.py <serial> tap "<text>" | dump | shot <name> | type "<text>" | key <code>
"""
import os, re, subprocess, sys, time

ADB = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk", "platform-tools", "adb.exe")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


class Dev:
    def __init__(self, serial="emulator-5554"):
        self.serial = serial

    def adb(self, *args, text=True):
        return subprocess.run([ADB, "-s", self.serial, *args], capture_output=True, text=text, encoding="utf-8" if text else None)

    def nodes(self):
        self.adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        x = self.adb("shell", "cat", "/sdcard/ui.xml").stdout or ""
        out = []
        for m in re.finditer(r"<node [^>]*>", x):
            n = m.group(0)
            g = lambda k: (re.search(k + r'="([^"]*)"', n) or [None, ""])[1]
            nums = list(map(int, re.findall(r"\d+", g("bounds"))))
            if len(nums) != 4:
                continue
            out.append({"text": g("text"), "desc": g("content-desc"), "click": g("clickable") == "true",
                        "x": (nums[0] + nums[2]) // 2, "y": (nums[1] + nums[3]) // 2, "bounds": nums})
        return out

    def find(self, text, exact=False, timeout=6.0):
        end = time.time() + timeout
        while time.time() < end:
            for n in self.nodes():
                for v in (n["text"], n["desc"]):
                    if v and ((v == text) if exact else (text.lower() in v.lower())):
                        return n
            time.sleep(0.6)
        return None

    def tap_text(self, text, exact=False, timeout=6.0):
        n = self.find(text, exact, timeout)
        if not n:
            raise RuntimeError(f"[{self.serial}] not found: {text!r}")
        self.tap(n["x"], n["y"])
        time.sleep(0.8)
        return n

    def exists(self, text, timeout=2.0):
        return self.find(text, timeout=timeout) is not None

    def tap(self, x, y):
        self.adb("shell", "input", "tap", str(x), str(y))

    def type(self, s):
        self.adb("shell", "input", "text", s.replace(" ", "%s"))

    def key(self, code):
        self.adb("shell", "input", "keyevent", str(code))

    def back(self):
        self.key(4)
        time.sleep(0.6)

    def swipe_up(self, dist=900):
        self.adb("shell", "input", "swipe", "540", "1800", "540", str(1800 - dist), "300")
        time.sleep(0.6)

    def shot(self, name):
        os.makedirs(os.path.join(ROOT, "qa", "screens"), exist_ok=True)
        data = subprocess.run([ADB, "-s", self.serial, "exec-out", "screencap", "-p"], capture_output=True).stdout
        with open(os.path.join(ROOT, "qa", "screens", f"{name}.png"), "wb") as f:
            f.write(data)

    def texts(self):
        return [n["text"] or n["desc"] for n in self.nodes() if n["text"] or n["desc"]]


if __name__ == "__main__":
    d = Dev(sys.argv[1])
    cmd = sys.argv[2]
    if cmd == "tap":
        d.tap_text(sys.argv[3])
    elif cmd == "dump":
        for t in d.texts():
            print(t)
    elif cmd == "shot":
        d.shot(sys.argv[3])
    elif cmd == "type":
        d.type(sys.argv[3])
    elif cmd == "key":
        d.key(sys.argv[3])
