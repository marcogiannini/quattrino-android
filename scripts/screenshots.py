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

LOG = []
def back(label):
    for _ in range(25):
        if any(x.get("text") == label for x in nodes()): return
        sh("input", "swipe", "540", "600", "540", "1500", "400"); time.sleep(1)
    raise SystemExit(f"non trovo risalendo «{label}»")
def years_data():
    s = demo("it-IT", LANGS["it-IT"]); s["transactions"] = {}
    k = 0
    for y in (2023, 2024, 2025, 2026):
        for m in range(1, 13):
            if y == 2023 and m < 9: continue
            for note, cat, cents, income in [("Stipendio", "stipendio", 185000, True), ("Affitto", "casa", 55000, False), ("Spesa", "alimentari", 36000, False), ("Benzina", "trasporti", 21000, False), ("Bolletta", "utenze", 19000 if m in (1, 2, 11, 12) else 9000, False), ("Cinema", "svago", 12000, False)]:
                k += 1
                c = cents if income else cents + (k * 7919 % 9000) - 300 * (y - 2023)
                s["transactions"][f"t{k}"] = dict(id=f"t{k}", type="income" if income else "expense", amountCents=c, categoryId="cat-" + cat, date=f"{y}-{m:02d}-10", note=note, createdAt=f"{1790000000000 + k:013d}-00000-demo0001", updatedAt=f"{1790000000000 + k:013d}-00000-demo0001")
    return s
NEWS = '<boolean name="newsPeople" value="true" />'
def has(x): return any((n.get("text") or "").startswith(x) or n.get("content-desc") == x for n in nodes())
try:
    # Guida iniziale.
    empty = demo("it-IT", LANGS["it-IT"])
    for k in ["transactions", "budgets", "recurring", "accounts", "goals"]: empty[k] = {}
    install_data(empty, NEWS); start(); assert has(t["gd.title"]), "guida"; shot("uso/1-guida")
    tap(t["gd.account"]); assert has(t["se.s.accounts"]) and has(t["ac.add"]), "sezione conti"
    sh("input", "keyevent", "4"); time.sleep(1); assert has(t["se.d.data"]), "indietro al menu"; shot("uso/2-impostazioni")
    for x in ["accounts", "categories", "data", "sync", "security", "general", "about"]:
        tap(t["se.s." + x]); shot("uso/3-" + x); tap(t["common.back"])
    # Storico di più anni.
    d = years_data(); install_data(d, NEWS); start(); assert not has(t["gd.title"]), "guida con molti dati"
    tap(t["nav.tx"]); shot("uso/4-movimenti")
    type_in(t["tx.searchPh"], "bolletta"); time.sleep(1); shot("uso/5-ricerca"); assert has(t["tx.searchAll"]) and has("40 movimenti"), "ricerca"
    install_data(d, NEWS); start(); tap(t["nav.tx"]); tap(t["tx.filters"]); shot("uso/6-filtri"); tap(t["ac.all"]); tap(t["ac.none"]); time.sleep(1); assert has(t["tx.filters"] + " (1)"), "filtro conto"; tap(t["tx.filters"] + " (1)")
    tap("Dicembre 2026 ▾"); time.sleep(1); shot("uso/7-mese"); tap(t["common.prevYear"]); tap("marzo 2025"); time.sleep(1); assert has("Marzo 2025"), "scelta mese"
    swipe(); tap("Bolletta"); time.sleep(1); shot("uso/8-modifica"); until(t["sheet.duplicate"]); tap(t["sheet.duplicate"]); time.sleep(2); shot("uso/9-copia"); assert has(t["sheet.new"]), "copia"
    until(t["common.save"]); shot("uso/10-copia-fine"); tap(t["common.save"]); time.sleep(1)
    back("Marzo 2025 ▾"); tap("Marzo 2025 ▾"); tap(t["mp.today"]); time.sleep(1); shot("uso/11-oggi")
    tap(t["nav.stats"]); shot("uso/12-riepilogo"); tap(t["st.tab.compare"]); time.sleep(1); shot("uso/13-confronti")
    install_data(d, NEWS); start(); tap(t["nav.budget"]); until(t["bu.choose"]); tap(t["bu.choose"]); time.sleep(1); tap("Casa"); time.sleep(1); shot("uso/14-budget"); assert has(t["bu.average"][:20]), "proposta"
    result = "ok"
except BaseException as e:
    result = f"errore: {e!r}"; shot("uso/errore"); LOG.append(repr([x.get("text") or x.get("content-desc") for x in nodes() if x.get("text") or x.get("content-desc")]))
crash = sh("logcat", "-d", "-b", "crash", check=False)
os.makedirs(OUT + "/uso", exist_ok=True)
open(OUT + "/uso/esito.txt", "w").write("\n".join([result, *LOG]) + "\nCRASH:\n" + crash[-4000:])
