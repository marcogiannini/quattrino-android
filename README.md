# Quattrino per Android

Versione nativa (Kotlin, Jetpack Compose) di [Quattrino](https://github.com/marcogiannini/quattrino), l'app per le spese personali. I dati restano sul telefono.

## Versione 0.2.0

Stesse funzioni e stesso aspetto della web app:

- Panoramica, movimenti, statistiche, budget e impostazioni
- Inserimento rapido, spese ricorrenti, scadenze dei prossimi 30 giorni
- Conti e giroconti, obiettivi di risparmio, foto dello scontrino
- Blocco dei dati con passphrase, tema scuro, chiaro o automatico, italiano e inglese
- Backup (anche cifrato) compatibile con la web app, esportazione CSV, importazione CSV ed Excel

Non ci sono la sincronizzazione e l'accesso al sito: l'app non usa la rete. Le foto degli scontrini restano sul telefono e non entrano nel backup.

## Compilare

La compilazione è in GitHub Actions (`.github/workflows/build.yml`). In locale: JDK 17, Android SDK 36, Gradle 8.13, `gradle assembleDebug`.

[Informativa sulla privacy](PRIVACY.md) · Licenza GPL 3 o successiva
