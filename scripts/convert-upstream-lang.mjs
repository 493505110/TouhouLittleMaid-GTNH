import { readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

const root = resolve(import.meta.dirname, '..');
const source = join(root, 'ref/upstream-1.20/src/main/resources/assets/touhou_little_maid/lang');
const destination = process.argv[2] ?? join(root, 'src/main/resources/assets/touhou_little_maid/lang');
const reference = join(root, 'src/main/resources/assets/touhou_little_maid/lang/en_US.lang');
const mod = 'touhou_little_maid';

const port = new Map(readFileSync(reference, 'utf8').split(/\r?\n/)
  .filter(line => !line.startsWith('#') && line.includes('='))
  .map(line => [line.slice(0, line.indexOf('=')), line.slice(line.indexOf('=') + 1)]));
const explicitAliases = new Map([
  ['entity.maid.name', 'entity.' + mod + '.maid'],
  ['gui.' + mod + '.maid.title', 'entity.' + mod + '.maid'],
  ['container.' + mod + '.snack_cabinet', 'block.' + mod + '.snack_cabinet'],
  ['tooltips.' + mod + '.maid_bed.desc', 'block.' + mod + '.maid_bed.tip'],
  ['tooltips.' + mod + '.snack_cabinet.desc', 'block.' + mod + '.snack_cabinet.tip'],
]);

function sourceKeys(key, achievements) {
  const aliased = explicitAliases.get(key);
  if (aliased) return [key, aliased];
  if (key.startsWith('achievement.' + mod + '.')) {
    return [key, achievements.get(key)];
  }
  const legacyName = key.match(/^(item|tile|entity)\.touhou_little_maid\.(.+)\.name$/);
  if (legacyName) {
    const [, type, name] = legacyName;
    if (type === 'tile') return [key, 'block.' + mod + '.' + name, 'item.' + mod + '.' + name];
    return [key, type + '.' + mod + '.' + name];
  }
  if (key.startsWith('tile.' + mod + '.')) return [key, 'block.' + key.slice('tile.'.length)];
  return [key];
}

function formatArguments(text) {
  let next = 1;
  return [...text.matchAll(/%%|%(?:(\d+)\$)?[sdf]/g)]
    .filter(([token]) => token !== '%%')
    .map(([, index]) => index ? Number(index) : next++)
    .sort((left, right) => left - right)
    .join(',');
}

const upstreamEnglish = JSON.parse(readFileSync(join(source, 'en_us.json'), 'utf8'));
const achievements = new Map();
for (const key of Object.keys(upstreamEnglish)) {
  const match = key.match(/^advancements\.touhou_little_maid\.[^.]+\.([^.]+)\.(title|description)$/);
  if (match) {
    const [, name, type] = match;
    achievements.set('achievement.' + mod + '.' + name + (type === 'description' ? '.desc' : ''), key);
  }
}

for (const path of readdirSync(source, { withFileTypes: true })) {
  if (!path.isFile() || !path.name.endsWith('.json') || ['en_us.json', 'zh_cn.json'].includes(path.name)) continue;
  const language = JSON.parse(readFileSync(join(source, path.name), 'utf8'));
  const locale = path.name.slice(0, -5).replace(/_([a-z]{2})$/, (_, region) => '_' + region.toUpperCase());
  const lines = ['# Touhou Little Maid 1.5.3 translations, CC BY-NC-SA 4.0. See NOTICE.md.'];
  let skippedFormats = 0;
  for (const [key, english] of port) {
    const value = sourceKeys(key, achievements).map(candidate => language[candidate]).find(candidate => typeof candidate === 'string');
    if (value === undefined) continue;
    if (formatArguments(value) !== formatArguments(english)) {
      skippedFormats++;
      continue;
    }
    const escaped = value.replace(/\r\n|\r|\n/g, '\\n')
      .replace(/ +$/g, spaces => '\\u0020'.repeat(spaces.length));
    lines.push(key + '=' + escaped);
  }
  writeFileSync(join(destination, locale + '.lang'), lines.join('\n') + '\n', 'utf8');
  console.log(locale + ' ' + (lines.length - 1) + ' translated, ' + skippedFormats + ' format mismatches');
}
