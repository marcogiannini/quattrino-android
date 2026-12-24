// Eseguito in CI: i backup scritti dall'app Android (in chiaro e cifrato) devono essere accettati dalla web app.
import { readFileSync } from 'node:fs';
import { readBackup } from '../webapp/src/core/backup';

for (const [file, passphrase] of [['sample-backup.json', undefined], ['sample-backup.quattrino', 'passphrase di prova']] as const) {
  const snapshot = await readBackup(new Uint8Array(readFileSync(`app/build/${file}`)), passphrase ? { passphrase } : {});
  const n = Object.keys(snapshot.transactions).length;
  if (n !== 1 || Object.keys(snapshot.goals).length !== 1 || Object.keys(snapshot.recurring).length !== 1) throw new Error(`${file}: contenuto inatteso`);
}
console.log('backup compatibile con la web app');
