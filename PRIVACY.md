# Informativa sulla privacy di Quattrino per Android

Ultimo aggiornamento: 29 dicembre 2026. Sviluppatore: Marco Giannini.

- L'app **non raccoglie, non invia e non condivide dati**. Lo sviluppatore non riceve nulla; l'app non contiene pubblicità né strumenti di analisi.
- Spese, entrate, categorie, note e foto degli scontrini restano nella memoria privata dell'app, sul tuo dispositivo.
- La rete si usa **solo per due cose, entrambe facoltative**: la lettura degli scontrini (vedi sotto) e la sincronizzazione (dalla versione 0.3.0), verso la destinazione che scegli tu:
  - il **tuo server**: con l'accesso con email e password i dati e le foto viaggiano su HTTPS e sono conservati sul server senza cifratura aggiuntiva; con la chiave di accesso i dati sono cifrati con la tua passphrase prima di partire. La password non viene salvata;
  - il **tuo Google Drive**, nella cartella nascosta dell'app, cifrati con la tua passphrase. L'app non vede gli altri tuoi file.
- Se sul telefono è attivo il backup di Android, il sistema può includere i dati dell'app nel backup del tuo account Google, secondo le regole di Google. Puoi disattivarlo nelle impostazioni del telefono.
- Il blocco con impronta o volto (dalla versione 0.6.0) è gestito da Android: l'app non riceve né conserva dati biometrici.
- Le notifiche delle scadenze si preparano sul telefono, senza inviare nulla.
- I backup su file si creano solo su tua richiesta, nella posizione che scegli tu. Sono cifrati **solo se imposti una passphrase** per il backup (dalla versione 0.2.0): quelli in chiaro conservali con cura.
- I collegamenti alla privacy e al codice sorgente si aprono nel browser, su GitHub.
- Le foto degli scontrini si scelgono con il selettore di Android: l'app vede solo quella che scegli.
- **Lettura degli scontrini** (dalla versione 0.14.0, facoltativa): la foto si legge **sul telefono** e non viene inviata a nessun servizio di lettura. La prima volta, se accetti, l'app scarica da GitHub il modello che serve (circa 31 MB): GitHub riceve l'indirizzo IP come per qualsiasi download, ma nessun dato tuo. Dallo scontrino si ricavano importo, data, metodo di pagamento e negozio; il resto del testo letto non viene conservato. La foto resta allegata al movimento, come le altre, finché non la togli. Per scattarla si apre la fotocamera del telefono: l'app non chiede il permesso "Fotocamera". Il modello si elimina da Impostazioni → Dati.
- Per cancellare i dati: disinstalla l'app o usa "Cancella dati" nelle impostazioni di Android. I file di backup che hai salvato vanno eliminati a parte.

Domande: [apri una segnalazione](https://github.com/marcogiannini/quattrino-android/issues).
