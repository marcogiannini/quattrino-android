<p align="center"><img src="docs/logo.svg" alt="Logo di Quattrino" width="128"></p>

# Quattrino per Android

Versione nativa (Kotlin, Jetpack Compose) di [Quattrino](https://github.com/marcogiannini/quattrino), l'app per le spese personali. I dati restano sul telefono, a meno che tu non attivi la sincronizzazione, con il tuo server o con Google Drive.

## Dove scaricarla

Sul Google Play Store, per ora in **prova chiusa**, riservata a chi è nell’elenco dei tester.

1. Scrivi a [info@marcosbox.com](mailto:info@marcosbox.com) indicando l’indirizzo Google che usi sul telefono.
2. Dopo essere stato aggiunto, [aderisci al test](https://play.google.com/apps/testing/com.marcosbox.quattrino) e installa l’app dal Play Store.

La sincronizzazione con Google Drive è presente ma non ancora aperta a tutti; quella con il proprio server funziona con la [web app di Quattrino](https://github.com/marcogiannini/quattrino).

*Quattrino for Android is currently in closed testing on Google Play: write to info@marcosbox.com to join.*

<<<<<<< HEAD
## Versione 0.8.0
=======
## Novità della 0.14.0: leggere gli scontrini (sperimentale)
>>>>>>> barra-scontrino

In un nuovo movimento tocca **Leggi scontrino** e scatta o scegli una foto: Quattrino compila importo, data, metodo di pagamento e nome del negozio, e allega la foto. Tu controlli e salvi.

<<<<<<< HEAD
- Panoramica, movimenti, statistiche, budget e impostazioni
- Inserimento rapido, spese ricorrenti, scadenze dei prossimi 30 giorni
- Categoria suggerita dalla nota, spese divise su più categorie
- Dividi il conto: quota a testa con mancia o comitiva con chi ha pagato cosa, con pulsante sulla schermata Home.
- Blocco con impronta o volto, widget "Nuova spesa", notifiche delle scadenze (blocco e notifiche sono facoltativi)
- Persone: con lo stesso server su più telefoni si segna chi ha pagato ogni spesa, con filtro e statistiche per persona
- Conti e giroconti, obiettivi di risparmio, foto dello scontrino
- Blocco dei dati con passphrase, tema scuro, chiaro o automatico, italiano, inglese, francese, spagnolo e tedesco
- Backup (anche cifrato) compatibile con la web app, esportazione CSV ed Excel, importazione CSV ed Excel
- Sincronizzazione facoltativa: con il proprio server (la web app installata, con email e password oppure chiave di accesso e passphrase) o con Google Drive, cifrata
- Con il server: foto degli scontrini e copie giornaliere con ripristino
=======
- **Si legge tutto sul telefono.** La foto non viene inviata a nessun servizio di lettura.
- **È facoltativo.** Il modello di lettura, circa 31 MB, non è nell'app: si scarica una sola volta da questo repository, e solo se lo chiedi. Si elimina da Impostazioni → Dati.
- **Nessun permesso in più.** Per scattare si apre la fotocamera del telefono.
- **Se l'importo non è sicuro, lo dice.** Il totale è considerato sicuro solo quando almeno due righe dello scontrino concordano. Le ricevute del solo POS sono sempre da confermare.
- **Avvisa dei doppioni**, per esempio quando si leggono lo scontrino e la ricevuta del POS dello stesso acquisto.
>>>>>>> barra-scontrino

È una funzione **in prova**, pensata per gli scontrini italiani: può sbagliare, soprattutto con carta rovinata, foto mosse o formati insoliti. Controlla sempre i dati prima di salvare. Su un Pixel 8 la lettura di uno scontrino lungo ha richiesto circa 4 secondi; su telefoni meno recenti può volerci di più.

Hai uno scontrino che non viene letto bene? [Apri una segnalazione](https://github.com/marcogiannini/quattrino-android/issues) con il testo dello scontrino, **senza dati personali** (codice fiscale, tessere, numeri di carta).

*New in 0.14.0 (experimental): on-device receipt reading, designed for Italian receipts. Photos never leave your phone.*

## Funzioni

**Ogni giorno**
- Entrate, uscite e trasferimenti tra i tuoi conti; inserimento rapido e duplicazione
- Categoria suggerita dalla nota, spese divise su più categorie, foto dello scontrino
- Spese ricorrenti e scadenze dei prossimi 30 giorni, con notifiche facoltative
- Widget "Nuova spesa" e "Dividi il conto": quota a testa con mancia, o comitiva con chi ha pagato cosa

**Per capire dove vanno i soldi**
- Panoramica a riquadri, statistiche per mese e anno, confronto tra più anni
- Budget, conti con saldo, obiettivi di risparmio
- Ricerca e filtri su tutti i movimenti

**In famiglia**
- Persone: con lo stesso server su più telefoni si segna chi ha pagato, con filtro e statistiche per persona

**I tuoi dati**
- Backup, anche cifrato, compatibile con la web app
- Importazione da CSV, Excel, OpenDocument e QIF, anche più file insieme, con scelta del conto e annullamento; esportazione in CSV, Excel e OpenDocument
- Blocco con passphrase, impronta o volto
- Sincronizzazione facoltativa: con il proprio server (la web app installata) o con Google Drive, cifrata. Con il server ci sono anche le foto degli scontrini e le copie giornaliere con ripristino

Tema scuro, chiaro o automatico. Italiano, inglese, francese, spagnolo e tedesco. Tutte le versioni sono in [CHANGELOG.md](CHANGELOG.md).

## Google Drive

Serve un progetto Google Cloud con la Drive API attiva, la schermata di consenso (ambito `drive.appdata`) e un client OAuth di tipo Android per `com.marcosbox.quattrino` con l'impronta SHA-1 del certificato con cui è firmata l'app. Per leggere gli stessi dati dalla web app, il suo client OAuth web deve stare nello stesso progetto.

## Compilare

La compilazione è in GitHub Actions (`.github/workflows/build.yml`). In locale: JDK 17, Android SDK 36, Gradle 8.13, `gradle assembleDebug`.

Il ramo `modelli` contiene i file per la lettura degli scontrini: le app pubblicate li scaricano da lì, quindi non va eliminato. Motore: ONNX Runtime. Modelli: PP-OCRv6 di PaddleOCR. Le licenze sono in [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).

[Informativa sulla privacy](PRIVACY.md) · Licenza GPL 3 o successiva
