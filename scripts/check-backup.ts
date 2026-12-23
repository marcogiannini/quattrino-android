// Eseguito in CI: il backup scritto dall'app Android deve essere accettato dalla web app.
import { readFileSync } from 'node:fs';
import { readBackup } from '../webapp/src/core/backup';

const snapshot = await readBackup(new Uint8Array(readFileSync('app/build/sample-backup.json')));
const n = Object.keys(snapshot.transactions).length;
if (n !== 1) throw new Error(`movimenti attesi 1, trovati ${n}`);
console.log('backup compatibile con la web app');
