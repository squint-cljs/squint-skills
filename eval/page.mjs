// Runs the scripts of an HTML file in node, in document order: node page.mjs www/index.html
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const file = path.resolve(process.argv[2]);
const dir = path.dirname(file);
const html = fs.readFileSync(file, 'utf8');
globalThis.window = globalThis;

const localPath = (src) => path.join(dir, src.replace(/^\//, '').replace(/[?#].*$/, ''));
const importMap = {};
const resolveSpecifiers = (js) =>
  js.replace(/(from\s*|import\s*\(\s*|import\s+)(['"])([^'"]+)\2/g, (m, pre, q, spec) => {
    const mapped = importMap[spec] ?? spec;
    return pre + q + (mapped.startsWith('/') ? '.' + mapped : mapped) + q;
  });

let i = 0;
for (const [, attrs, body] of html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/gi)) {
  const type = attrs.match(/type\s*=\s*["']?([\w/+-]+)/i)?.[1]?.toLowerCase();
  if (type === 'importmap') { Object.assign(importMap, JSON.parse(body).imports ?? {}); continue; }
  if (type && type !== 'module' && !type.includes('javascript')) continue;
  const module = type === 'module';
  const src = attrs.match(/src\s*=\s*["']([^"']+)["']/i)?.[1];
  if (src && /^https?:/.test(src)) throw new Error(`Remote script: ${src}`);
  const code = src ? fs.readFileSync(localPath(src), 'utf8') : body;
  if (module) {
    const out = path.join(dir, `_inline_${i++}.mjs`);
    fs.writeFileSync(out, resolveSpecifiers(code));
    await import(pathToFileURL(out));
  } else {
    (0, eval)(code);
  }
}
