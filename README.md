# Quattrino per Android

Versione nativa (Kotlin, Jetpack Compose) di [Quattrino](https://github.com/marcogiannini/quattrino), l'app per le spese personali. I dati restano sul telefono.

## Versione 0.5.0

Stesse funzioni e stesso aspetto della web app:

- Panoramica, movimenti, statistiche, budget e impostazioni
- Inserimento rapido, spese ricorrenti, scadenze dei prossimi 30 giorni
- Conti e giroconti, obiettivi di risparmio, foto dello scontrino
- Blocco dei dati con passphrase, tema scuro, chiaro o automatico, italiano, inglese, francese, spagnolo e tedesco
- Backup (anche cifrato) compatibile con la web app, esportazione CSV, importazione CSV ed Excel
- Sincronizzazione facoltativa: con il proprio server (la web app installata, con email e password oppure chiave di accesso e passphrase) o con Google Drive, cifrata
- Con il server: foto degli scontrini e copie giornaliere con ripristino

Senza sincronizzazione i dati restano sul telefono.

## Google Drive

Serve un progetto Google Cloud con la Drive API attiva, la schermata di consenso (ambito `drive.appdata`) e un client OAuth di tipo Android per `com.marcosbox.quattrino` con l'impronta SHA-1 del certificato con cui è firmata l'app. Per leggere gli stessi dati dalla web app, il suo client OAuth web deve stare nello stesso progetto.

## Compilare

La compilazione è in GitHub Actions (`.github/workflows/build.yml`). In locale: JDK 17, Android SDK 36, Gradle 8.13, `gradle assembleDebug`.

[Informativa sulla privacy](PRIVACY.md) · Licenza GPL 3 o successiva
