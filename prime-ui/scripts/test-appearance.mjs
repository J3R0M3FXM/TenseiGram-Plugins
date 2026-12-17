import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';

const read = (path) => readFileSync(path, 'utf8');
const index = read('index.html');
const runtime = read('lib/appearance.ts');
const styles = read('app/appearance.css');
const header = read('app/components/prime-identity-header.tsx');
assert.match(index, /name="color-scheme" content="light"/);
assert.match(index, /dataset\.primeTheme='light'/);
assert.match(runtime, /dataset\.primeTheme = "light"/);
assert.match(runtime, /colorScheme = "light"/);
assert.doesNotMatch(`${index}\n${runtime}`, /prefers-color-scheme|colorScheme === ["']dark|prime_appearance_v1|AppearanceControl/);
assert.doesNotMatch(header, /AppearanceControl/);
assert.match(styles, /color-scheme:\s*light\s*!important/);
function cssFiles(directory) {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const path = join(directory, entry.name);
    return entry.isDirectory() ? cssFiles(path) : path.endsWith('.css') ? [path] : [];
  });
}
for (const path of cssFiles('app')) {
  assert.doesNotMatch(read(path), /data-prime-theme\s*=\s*["']?dark|data-prime-personalized/, `${path} retains a dark appearance rule`);
}
console.log('PASS: PRIME Shopfront and Admin are fixed to light mode with no appearance selector or system-theme handlers.');
