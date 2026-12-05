// Copie la page du réveil (une seule source : ../reveil/index.html) dans l'app.
import { mkdirSync, copyFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const app = join(dirname(fileURLToPath(import.meta.url)), '..');
mkdirSync(join(app, 'www'), { recursive: true });
copyFileSync(join(app, '..', 'reveil', 'index.html'), join(app, 'www', 'index.html'));
console.log('www/index.html prêt');
