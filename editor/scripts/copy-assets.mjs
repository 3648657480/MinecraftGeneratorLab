import { cpSync, mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const target = join(root, 'dist', 'renderer');
mkdirSync(target, { recursive: true });
for (const name of ['index.html', 'styles.css']) {
  cpSync(join(root, 'src', 'renderer', name), join(target, name));
}
console.log('copied renderer assets to', target);
