import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

test('Mini App and Android deep link scheme match', () => {
  const app = readFileSync('miniapp/app.js', 'utf8');
  const manifest = readFileSync('android/app/src/main/AndroidManifest.xml', 'utf8');
  assert.match(app, /passauth:\/\/scan\?session=/);
  assert.match(manifest, /android:scheme="passauth"/);
  assert.match(manifest, /android:host="scan"/);
});
test('No result endpoint exists in initial scaffold', () => {
  const app = readFileSync('miniapp/app.js', 'utf8');
  assert.doesNotMatch(app, /submitResult|verified:\s*true/);
});
