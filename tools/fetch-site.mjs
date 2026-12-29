// Downloads the AutoTrade UI (index.html, images) from https://autotrade.site.je
// and the Vazirmatn fonts from jsDelivr into ./build_site for the APK build.
// The host serves an InfinityFree AES challenge; this solves it (same algorithm
// as ApiClient.kt) and keeps the __test cookie.
import fs from 'fs';
import path from 'path';
import vm from 'vm';

const BASE = 'https://autotrade.site.je';
const UA = 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36';
const OUT = process.argv[2] || 'build_site';

let cookie = '';
let aesSrc = '';

async function solveChallenge(html) {
  const m = html.match(/var a=toNumbers\("([0-9a-f]+)"\),b=toNumbers\("([0-9a-f]+)"\),c=toNumbers\("([0-9a-f]+)"\)/);
  if (!m) return '';
  if (!aesSrc) {
    const r = await fetch(BASE + '/aes.js', { headers: { 'User-Agent': UA } });
    aesSrc = await r.text();
  }
  const ctx = {};
  vm.createContext(ctx);
  vm.runInContext(aesSrc, ctx);
  const h2b = (s) => s.match(/../g).map((x) => parseInt(x, 16));
  const out = ctx.slowAES.decrypt(h2b(m[3]), 2, h2b(m[1]), h2b(m[2]));
  return out.map((x) => (x < 16 ? '0' : '') + x.toString(16)).join('');
}

async function getBuffer(url, isRetry = false) {
  const headers = { 'User-Agent': UA, Accept: '*/*' };
  if (cookie && url.startsWith(BASE)) headers.Cookie = '__test=' + cookie;
  const res = await fetch(url, { headers, signal: AbortSignal.timeout(30000) });
  const buf = Buffer.from(await res.arrayBuffer());
  if (url.startsWith(BASE) && !isRetry && buf.length < 4000) {
    const text = buf.toString('utf8');
    if (text.includes('slowAES.decrypt') && text.includes('aes.js')) {
      const c = await solveChallenge(text);
      if (c) {
        cookie = c;
        return getBuffer(url, true);
      }
    }
  }
  if (!res.ok) throw new Error(`GET ${url} -> ${res.status}`);
  return buf;
}

function save(rel, buf) {
  const p = path.join(OUT, rel);
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, buf);
  console.log('saved', rel, buf.length);
}

save('index.html', await getBuffer(BASE + '/'));
save('site.webmanifest', await getBuffer(BASE + '/site.webmanifest'));

const files = [
  'images/logo.svg', 'images/favicon-32.png', 'images/apple-touch-icon.png',
  'images/icon-192.png', 'images/icon-512.png',
  'images/car-1.png', 'images/car-2.png', 'images/car-3.png', 'images/car-4.png', 'images/car-5.png',
];
for (const f of files) save(f, await getBuffer(BASE + '/' + f));

const fonts = ['Regular', 'Medium', 'SemiBold', 'Bold', 'Black'];
for (const f of fonts) {
  const url = `https://cdn.jsdelivr.net/gh/rastikerdar/vazirmatn@v33.003/fonts/webfonts/Vazirmatn-${f}.woff2`;
  save(`fonts/Vazirmatn-${f}.woff2`, await getBuffer(url));
}
console.log('fetch-site done');
