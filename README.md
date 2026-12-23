# Quattrino per Android

Versione nativa (Kotlin, Jetpack Compose) di [Quattrino](https://github.com/marcogiannini/quattrino), l'app per le spese personali. I dati restano sul telefono.

## Versione 0.1.0

- Entrate e uscite con categoria, data, pagamento e nota
- Riepilogo del mese per categoria e ricerca nello storico
- Categorie predefinite e personalizzate
- Spese ricorrenti importate dalla web app
- Backup su file, compatibile con la web app (senza passphrase)

Ancora da fare: conti, budget, obiettivi, statistiche, gestione delle ricorrenze, scontrini, sincronizzazione.

## Compilare

La compilazione è in GitHub Actions (`.github/workflows/build.yml`). In locale: JDK 17, Android SDK 36, Gradle 8.13, `gradle assembleDebug`.

[Informativa sulla privacy](PRIVACY.md) · Licenza GPL 3 o successiva
