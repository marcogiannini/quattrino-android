import subprocess, time, re, os, xml.etree.ElementTree as ET
os.makedirs("out", exist_ok=True)
def sh(*a): return subprocess.run(["adb", "shell", *a], capture_output=True, text=True).stdout
def nodes():
    for _ in range(5):
        sh("uiautomator", "dump", "/sdcard/ui.xml"); x = sh("cat", "/sdcard/ui.xml")
        if x.startswith("<?xml"): return list(ET.fromstring(x.encode()).iter("node"))
        time.sleep(2)
    return []
def tap(t):
    n = [x for x in nodes() if x.get("text") == t][0]; a = list(map(int, re.findall(r"\d+", n.get("bounds"))))
    sh("input", "tap", str((a[0] + a[2]) // 2), str((a[1] + a[3]) // 2)); time.sleep(1)
def shot(n): open(f"out/{n}.png", "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
sh("am", "start", "-W", "-n", "com.marcosbox.provascontrini/.MainActivity"); time.sleep(3); shot("1")
tap("Confronta tre modi di leggere (più lento)"); tap("Prova con un esempio finto"); time.sleep(2); shot("2")
for _ in range(60):
    t = [x.get("text") for x in nodes()]
    if any(x and (x.startswith("Finito") or x.startswith("Non riuscito") or x.startswith("Memoria")) for x in t): break
    time.sleep(4)
shot("3"); open("out/testo.txt", "w").write("\n---\n".join(x for x in t if x) + "\nCRASH:\n" + sh("logcat", "-d", "-b", "crash")[-3000:])
