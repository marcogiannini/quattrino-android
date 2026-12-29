<p align="center"><img src="docs/logo.svg" alt="Logo di Quattrino" width="128"></p>

# Quattrino per Android

Versione nativa (Kotlin, Jetpack Compose) di [Quattrino](https://github.com/marcogiannini/quattrino), l'app per le spese personali. I dati restano sul telefono, a meno che tu non attivi la sincronizzazione, con il tuo server o con Google Drive.

## Dove scaricarla

Sul Google Play Store, per ora in **prova chiusa**, riservata a chi è nell’elenco dei tester.

1. Scrivi a [info@marcosbox.com](mailto:info@marcosbox.com) indicando l’indirizzo Google che usi sul telefono.
2. Dopo essere stato aggiunto, [aderisci al test](https://play.google.com/apps/testing/com.marcosbox.quattrino) e installa l’app dal Play Store.

La sincronizzazione con Google Drive è presente ma non ancora aperta a tutti; quella con il proprio server funziona con la [web app di Quattrino](https://github.com/marcogiannini/quattrino).

*Quattrino for Android is currently in closed testing on Google Play: write to info@marcosbox.com to join.*

## Versione 0.13.0

Stesse funzioni e stesso aspetto della web app:

- Panoramica, movimenti, statistiche (con tutti gli anni e il confronto tra più anni), budget e impostazioni
- Inserimento rapido, spese ricorrenti, scadenze dei prossimi 30 giorni
- Categoria suggerita dalla nota, spese divise su più categorie
- Dividi il conto: quota a testa con mancia o comitiva con chi ha pagato cosa, con pulsante sulla schermata Home.
- Blocco con impronta o volto, widget "Nuova spesa", notifiche delle scadenze (blocco e notifiche sono facoltativi)
- Persone: con lo stesso server su più telefoni si segna chi ha pagato ogni spesa, con filtro e statistiche per persona
- Conti e trasferimenti tra conti (tra i movimenti, fuori dai totali), obiettivi di risparmio, foto dello scontrino
- Blocco dei dati con passphrase, tema scuro, chiaro o automatico, italiano, inglese, francese, spagnolo e tedesco
- Backup (anche cifrato) compatibile con la web app, esportazione in CSV, Excel (`.xlsx`, `.xls`) e OpenDocument (`.ods`, `.odt`), importazione dagli stessi formati e da QIF, anche più file insieme, con scelta del conto, abbinamento delle categorie e annullamento dell'ultima importazione
- Sincronizzazione facoltativa: con il proprio server (la web app installata, con email e password oppure chiave di accesso e passphrase) o con Google Drive, cifrata
- Con il server: foto degli scontrini e copie giornaliere con ripristino

Senza sincronizzazione i dati restano sul telefono.

## Google Drive

Serve un progetto Google Cloud con la Drive API attiva, la schermata di consenso (ambito `drive.appdata`) e un client OAuth di tipo Android per `com.marcosbox.quattrino` con l'impronta SHA-1 del certificato con cui è firmata l'app. Per leggere gli stessi dati dalla web app, il suo client OAuth web deve stare nello stesso progetto.

## Compilare

La compilazione è in GitHub Actions (`.github/workflows/build.yml`). In locale: JDK 17, Android SDK 36, Gradle 8.13, `gradle assembleDebug`.

[Informativa sulla privacy](PRIVACY.md) · Licenza GPL 3 o successiva
