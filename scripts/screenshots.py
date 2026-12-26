"""Fotografa Quattrino su un emulatore, con dati di esempio, nelle cinque lingue."""
import json, os, re, subprocess, time, datetime as dt
import xml.etree.ElementTree as ET

PKG = "com.marcosbox.quattrino"
OUT = "screenshots-out"
TODAY = dt.date.today()

def sh(*args, check=True):
    return subprocess.run(["adb", "shell", *args], check=check, capture_output=True, text=True).stdout

LANGS = {
    "it-IT": dict(tabs=["Movimenti", "Statistiche", "Budget", "Impostazioni"], notes=["Spesa settimanale", "Cena con amici", "Benzina", "Affitto", "Bolletta luce", "Farmacia", "Cinema", "Stipendio", "Abbonamento treno", "Palestra"], account="Conto corrente", goal="Vacanze estive"),
    "en-US": dict(notes=["Weekly groceries", "Dinner with friends", "Fuel", "Rent", "Electricity bill", "Pharmacy", "Cinema", "Salary", "Train pass", "Gym"], account="Bank account", goal="Summer holidays"),
    "fr-FR": dict(notes=["Courses de la semaine", "Dîner entre amis", "Carburant", "Loyer", "Électricité", "Pharmacie", "Cinéma", "Salaire", "Abonnement train", "Salle de sport"], account="Compte courant", goal="Vacances d’été"),
    "es-ES": dict(notes=["Compra semanal", "Cena con amigos", "Gasolina", "Alquiler", "Factura de luz", "Farmacia", "Cine", "Nómina", "Abono de tren", "Gimnasio"], account="Cuenta corriente", goal="Vacaciones de verano"),
    "de-DE": dict(notes=["Wocheneinkauf", "Abendessen mit Freunden", "Tanken", "Miete", "Stromrechnung", "Apotheke", "Kino", "Gehalt", "Zugabo", "Fitnessstudio"], account="Girokonto", goal="Sommerurlaub"),
}

def demo(locale, info):
    n = info["notes"]
    stamp = lambda i: f"{1790000000000 + i:013d}-00000-demo0001"
    s = {"schema": 4, "settings": {"currency": "EUR", "locale": locale, "updatedAt": stamp(0)}}
    for t in ["transactions", "categories", "budgets", "recurring", "accounts", "transfers", "goals"]:
        s[t] = {}
    def put(table, key, **r):
        s[table][key] = dict(id=key, updatedAt=stamp(len(s[table]) + 1), **r)
    def tx(i, note, cat, cents, days, pay="debit", income=False):
        put("transactions", f"tx{i}", type="income" if income else "expense", amountCents=cents, categoryId="cat-" + cat,
            date=(TODAY - dt.timedelta(days=days)).isoformat(), note=note, payment=pay, accountId="acc1", createdAt=stamp(i))
    first = TODAY.day - 1
    tx(1, n[0], "alimentari", 7840, 0)
    tx(2, n[1], "ristoranti", 4600, min(1, first), "credit")
    tx(3, n[2], "auto", 5500, min(2, first))
    tx(4, n[5], "salute", 1890, min(3, first), "cash")
    tx(5, n[6], "svago", 1800, min(5, first), "wallet")
    tx(6, n[4], "utenze", 8420, min(8, first), "direct-debit")
    tx(7, n[0], "alimentari", 6315, min(9, first))
    tx(8, n[8], "trasporti", 3900, min(12, first), "wallet")
    tx(9, n[3], "casa", 55000, first, "transfer")
    tx(10, n[7], "stipendio", 185000, first, "transfer", True)
    for m in range(1, 6):
        d = (TODAY.replace(day=1) - dt.timedelta(days=30 * m - 15))
        back = (TODAY - d).days
        for j, (note, cat, cents) in enumerate([(n[0], "alimentari", 26000 + 1700 * m), (n[3], "casa", 55000), (n[2], "auto", 9000 + 900 * (m % 3)), (n[1], "ristoranti", 7000 + 1300 * (m % 2)), (n[4], "utenze", 9800)]):
            tx(100 + m * 10 + j, note, cat, cents, back)
        tx(100 + m * 10 + 9, n[7], "stipendio", 185000, back, "transfer", True)
    put("accounts", "acc1", name=info["account"], openingCents=120000, since=(TODAY - dt.timedelta(days=200)).isoformat())
    put("budgets", "budget-total", amountCents=130000)
    for cat, cents in [("alimentari", 35000), ("ristoranti", 12000), ("auto", 15000), ("svago", 6000)]:
        put("budgets", "budget-cat-" + cat, categoryId="cat-" + cat, amountCents=cents)
    for i, (note, cat, cents, days) in enumerate([(n[3], "casa", 55000, 7), (n[9], "sport", 3500, 1), (n[8], "trasporti", 3900, 18)]):
        put("recurring", f"rc{i}", type="expense", amountCents=cents, categoryId="cat-" + cat, note=note, frequency="monthly",
            startDate=(TODAY + dt.timedelta(days=days)).isoformat(), endDate=None)
    put("goals", "goal1", name=info["goal"], targetCents=150000, savedCents=90000, dueDate=(TODAY + dt.timedelta(days=200)).isoformat())
    return s

def install_data(data, extra=""):
    sh("am", "force-stop", PKG)
    open("data.json", "w").write(json.dumps(data, ensure_ascii=False))
    open("app.xml", "w").write('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="tutorial" value="true" /><long name="backupAt" value="' + str(int(time.time() * 1000)) + '" />' + extra + "</map>")
    for src, dst in [("data.json", "files/quattrino.json"), ("app.xml", "shared_prefs/app.xml")]:
        subprocess.run(["adb", "push", src, "/data/local/tmp/" + src], check=True, capture_output=True)
        sh("run-as", PKG, "mkdir", "-p", dst.split("/")[0])
        sh("run-as", PKG, "cp", "/data/local/tmp/" + src, dst)

def start(*extra):
    sh("am", "start", "-W", "-n", PKG + "/.MainActivity", *extra)
    time.sleep(4)

def nodes():
    for _ in range(5):
        sh("uiautomator", "dump", "/sdcard/ui.xml", check=False)
        xml = sh("cat", "/sdcard/ui.xml", check=False)
        if xml.startswith("<?xml"):
            return list(ET.fromstring(xml.encode()).iter("node"))
        time.sleep(2)
    return []

def tap(label):
    found = [x for x in nodes() if x.get("text") == label or x.get("content-desc") == label]
    if not found:
        raise SystemExit(f"non trovo «{label}»")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", found[-1].get("bounds")))
    sh("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(2)

def shot(name):
    os.makedirs(os.path.dirname(f"{OUT}/{name}.png"), exist_ok=True)
    with open(f"{OUT}/{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)

def texts(lang):
    """Legge le etichette delle schede direttamente dai testi dell'app."""
    out = {}
    for path in ["app/src/main/java/com/marcosbox/quattrino/ui/Texts.kt", "app/src/main/java/com/marcosbox/quattrino/ui/TextsOther.kt"]:
        src = open(path, encoding="utf-8").read()
        for name, body in re.findall(r"private fun ([a-z]{2})\d\(m: HashMap<String, String>\) \{\n(.*?)\n\}", src, re.S):
            if name == lang:
                out.update(re.findall(r'm\["([^"]+)"\] = "((?:[^"\\]|\\.)*)"', body))
    return out

# barra di stato pulita
sh("settings", "put", "global", "sysui_demo_allowed", "1")
def demo_bar():
    for cmd in [("enter",), ("clock", "-e", "hhmm", "0930"), ("battery", "-e", "level", "100", "-e", "plugged", "false"), ("network", "-e", "wifi", "show", "-e", "level", "4", "-e", "mobile", "hide"), ("notifications", "-e", "visible", "false")]:
        sh("am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command", *cmd)

sh("logcat", "-c")
demo_bar()
t = texts("it")
t.update(dict(re.findall(r'm\["([^"]+)"\] = "((?:[^"\\]|\\.)*)"', open("app/src/main/java/com/marcosbox/quattrino/ui/TextsBill.kt", encoding="utf-8").read().split("fun billEn")[0])))
def type_in(label, value):
    tap(label); sh("input", "text", value); time.sleep(1); sh("input", "keyevent", "4"); time.sleep(1)
def swipe():
    sh("input", "swipe", "540", "1600", "540", "500", "500"); time.sleep(2)

t.update(dict(re.findall(r'm\["([^"]+)"\] = "((?:[^"\\]|\\.)*)"', open("app/src/main/java/com/marcosbox/quattrino/ui/TextsPeople.kt", encoding="utf-8").read().split("fun peopleEn")[0])))
def until(label):
    for _ in range(25):
        if any(x.get("text") == label for x in nodes()): return
        swipe()
    raise SystemExit(f"non trovo scorrendo «{label}»")
try:
    # Primo avvio: tutorial completo.
    sh("pm", "clear", PKG); start()
    seen = {x.get("text") for x in nodes()}
    w = t if t["tut.next"] in seen else texts("en")
    for _ in range(3): tap(w["tut.next"])
    shot("persone/1-tutorial")
    # Chi aveva già l'app: solo la novità.
    install_data(demo("it-IT", LANGS["it-IT"])); start(); shot("persone/2-novita")
    tap(t["tut.openPeople"]); time.sleep(1); shot("persone/3-persone")
    tap(t["pe.add"]); time.sleep(1); type_in(t["pe.name"], "Marco"); shot("persone/4-nuova"); tap(t["common.save"])
    time.sleep(1); shot("persone/5-aggiunta")
    until(t["pe.meNone"]); tap(t["pe.meNone"]); shot("persone/6-menu"); tap("Marco"); time.sleep(1)
    until(t["pe.assign"]); shot("persone/7-assegna")
    sh("am", "force-stop", PKG); start()
    assert not any(x.get("text") == t["tut.openPeople"] for x in nodes()), "la novità ricompare"
    tap(t["app.add"]); time.sleep(1); swipe(); shot("persone/8-movimento")
    # Dati con persone.
    d = demo("it-IT", LANGS["it-IT"]); d["schema"] = 5
    d["people"] = {k: dict(id=k, name=n, color=c, updatedAt="1790000000001-00000-demo0001") for k, n, c in [("per-a", "Marco", "#2f9e44"), ("per-b", "Anna", "#1c7ed6")]}
    for i, x in enumerate(d["transactions"].values()):
        who = ["per-a", "per-b", "shared", None][i % 4]
        if who: x["personId"] = who
    install_data(d, '<boolean name="newsPeople" value="true" />'); start()
    tap(t["nav.tx"]); shot("persone/9-movimenti")
    tap(t["pe.all"]); tap("Anna"); shot("persone/10-filtro")
    tap(t["nav.stats"]); until(t["pe.stats"]); swipe(); shot("persone/11-statistiche")
    crash = subprocess.run(["adb", "logcat", "-d", "-b", "crash"], capture_output=True, text=True).stdout
    with open(f"{OUT}/persone/esito.txt", "w") as f: f.write("fine\ncrash:\n" + crash[-6000:])
except BaseException as e:
    shot("persone/errore")
    with open(OUT + "/persone/errore.txt", "w") as f:
        f.write(repr(e) + "\n" + "\n".join(x.get("text") or "" for x in nodes()))
        f.write(subprocess.run(["adb", "logcat", "-d", "-b", "crash"], capture_output=True, text=True).stdout[-6000:])
