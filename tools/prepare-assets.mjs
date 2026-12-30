// Builds app/src/main/assets/www from ./build_site:
// - copies index.html, site.webmanifest, images, fonts
// - skips car-*.png (converted to JPEG by tools/compress_images.py)
// - replaces the CDN font stylesheet with local @font-face rules
// - injects the native bridge shim (AUTOTRADE_API_BASE + fetch -> AutoTradeNative)
// - injects the app-shell bootstrap (native session -> web session, route guard, logout)
import fs from 'fs';
import path from 'path';

const root = process.cwd();
const site = path.join(root, 'build_site');
const outDir = path.join(root, 'app', 'src', 'main', 'assets', 'www');
fs.mkdirSync(outDir, { recursive: true });

for (const dir of ['images', 'fonts']) {
  const srcDir = path.join(site, dir);
  const dstDir = path.join(outDir, dir);
  fs.mkdirSync(dstDir, { recursive: true });
  for (const f of fs.readdirSync(srcDir)) {
    if (dir === 'images' && /^car-\d+\.png$/.test(f)) continue;
    fs.copyFileSync(path.join(srcDir, f), path.join(dstDir, f));
  }
}
if (fs.existsSync(path.join(site, 'site.webmanifest'))) {
  fs.copyFileSync(path.join(site, 'site.webmanifest'), path.join(outDir, 'site.webmanifest'));
}

let html = fs.readFileSync(path.join(site, 'index.html'), 'utf8');
// Use the compact JPEG copies of the landing photos inside the APK.
html = html.replace(/images\/car-(\d+)\.png/g, 'images/car-$1.jpg');

const fontStyle = `<style>
    @font-face { font-family:'Vazirmatn'; src:url('fonts/Vazirmatn-Regular.woff2') format('woff2'); font-weight:400; font-style:normal; font-display:swap; }
    @font-face { font-family:'Vazirmatn'; src:url('fonts/Vazirmatn-Medium.woff2') format('woff2'); font-weight:500; font-style:normal; font-display:swap; }
    @font-face { font-family:'Vazirmatn'; src:url('fonts/Vazirmatn-SemiBold.woff2') format('woff2'); font-weight:600; font-style:normal; font-display:swap; }
    @font-face { font-family:'Vazirmatn'; src:url('fonts/Vazirmatn-Bold.woff2') format('woff2'); font-weight:700; font-style:normal; font-display:swap; }
    @font-face { font-family:'Vazirmatn'; src:url('fonts/Vazirmatn-Black.woff2') format('woff2'); font-weight:900; font-style:normal; font-display:swap; }
  </style>`;

const cdnFont = /<link[^>]+Vazirmatn-font-face\.css[^>]*>/i;
if (cdnFont.test(html)) {
  html = html.replace(cdnFont, fontStyle);
} else {
  html = html.replace('</head>', `${fontStyle}\n</head>`);
}

const shim = `<script>
  // AutoTrade Android bridge: routes /api requests through the native client.
  (function () {
    window.AUTOTRADE_API_BASE = 'https://autotrade.site.je';
    var BASE = window.AUTOTRADE_API_BASE;
    var origFetch = window.fetch ? window.fetch.bind(window) : null;
    var seq = 0, pending = {};

    window.__atNativeDone = function (id, status, b64) {
      var p = pending[id];
      if (!p) return;
      delete pending[id];
      if (!status || status <= 0) { p.reject(new TypeError('Failed to fetch')); return; }
      p.resolve({ status: status, b64: b64 || '' });
    };

    function decode(b64) {
      var bin = atob(b64 || '');
      var bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      if (typeof TextDecoder !== 'undefined') return new TextDecoder('utf-8').decode(bytes);
      return decodeURIComponent(escape(bin));
    }

    window.fetch = function (input, init) {
      var url = typeof input === 'string' ? input : ((input && input.url) || '');
      if (window.AutoTradeNative && url.indexOf(BASE + '/api') === 0) {
        init = init || {};
        var headers = {};
        var h = init.headers || {};
        if (typeof Headers !== 'undefined' && h instanceof Headers) {
          h.forEach(function (v, k) { headers[k] = v; });
        } else if (Array.isArray(h)) {
          h.forEach(function (pair) { headers[pair[0]] = pair[1]; });
        } else {
          for (var k in h) if (Object.prototype.hasOwnProperty.call(h, k)) headers[k] = h[k];
        }
        var body = init.body == null ? '' : String(init.body);
        var id = 'r' + (++seq);
        return new Promise(function (resolve, reject) {
          pending[id] = { resolve: resolve, reject: reject };
          try {
            window.AutoTradeNative.request(id, String(init.method || 'GET'), url, JSON.stringify(headers), body);
          } catch (e) {
            delete pending[id];
            reject(new TypeError('Failed to fetch'));
          }
        }).then(function (r) {
          var text = decode(r.b64);
          // 401 means the native session was revoked/expired: notify the native side
          // so the app returns to the login screen (the web layer also clears its session).
          if (r.status === 401 && window.AutoTradeNative && window.__atNativeLoggedIn) {
            window.__atNativeLoggedIn = false;
            try { window.AutoTradeNative.sessionRejected(); } catch (e) {}
          }
          if (typeof Response !== 'undefined') {
            return new Response(text, { status: r.status, headers: { 'Content-Type': 'application/json; charset=utf-8' } });
          }
          return {
            ok: r.status >= 200 && r.status < 300, status: r.status,
            json: function () { return Promise.resolve(JSON.parse(text)); },
            text: function () { return Promise.resolve(text); }
          };
        });
      }
      if (origFetch) return origFetch(input, init);
      return Promise.reject(new TypeError('Failed to fetch'));
    };
  })();

  // AutoTrade Android app shell: the native login screen (LoginActivity) owns
  // the session. This script seeds the web session from the native store,
  // keeps the app on its role home route, and returns to the native login
  // screen when the user logs out.
  (function () {
    if (!window.AutoTradeNative) return;
    var SESSION_KEY = 'autotrade_session_v17';
    function readNative() {
      try { return window.AutoTradeNative.getSession() || ''; } catch (e) { return ''; }
    }
    var raw = readNative();
    window.__atNativeLoggedIn = !!raw;
    try {
      if (raw) {
        var s = JSON.parse(raw);
        var sess;
        if (s.role === 'customer') {
          var c = s.customer || {};
          sess = {
            token: s.token || '',
            role: 'customer',
            customerId: c.id || '',
            name: c.name || '',
            phone: c.phone || '',
            city: c.city || ''
          };
        } else {
          var d = s.dealer || {};
          sess = {
            token: s.token || '',
            role: 'dealer',
            dealerId: d.id || '',
            ownerName: d.ownerName || '',
            phone: d.phone || '',
            nationalId: d.nationalId || ''
          };
        }
        localStorage.setItem(SESSION_KEY, JSON.stringify(sess));
      }
    } catch (e) {}
    try {
      var origRemove = Storage.prototype.removeItem;
      Storage.prototype.removeItem = function (key) {
        if (key === SESSION_KEY && raw) {
          raw = '';
          window.__atNativeLoggedIn = false;
          try { window.AutoTradeNative.logout(); } catch (e) {}
        }
        return origRemove.apply(this, arguments);
      };
    } catch (e) {}
    var role = 'dealer';
    try { role = (JSON.parse(raw || '{}').role === 'customer') ? 'customer' : 'dealer'; } catch (e) {}
    var homeRoute = role === 'customer' ? '/customer' : '/dashboard';
    function forceRoute() {
      var h = location.hash.replace(/^#/, '');
      var onLoginScreen = (h === '' || h === '/' || h === '/login' || h === '/login/dealer' || h === '/login/customer' || h === '/register' || h === '/register/dealer' || h === '/register/customer');
      var onCustomerRoute = (h === '/customer' || h.indexOf('/customer/') === 0);
      var onDealerRoute = (h === '/dashboard' || h === '/inventory' || h.indexOf('/inventory/') === 0 || h === '/marketplace' || h === '/cart' || h === '/profile');
      if (raw && (onLoginScreen || (role === 'customer' && onDealerRoute) || (role === 'dealer' && onCustomerRoute))) {
        location.hash = homeRoute;
      } else if (!raw && !onLoginScreen) {
        location.hash = '/login';
      }
    }
    window.addEventListener('DOMContentLoaded', forceRoute);
    window.addEventListener('hashchange', forceRoute);
  })();
</script>`;

if (!html.includes('<head>')) throw new Error('index.html has no <head>');
html = html.replace('<head>', `<head>\n${shim}`);

fs.writeFileSync(path.join(outDir, 'index.html'), html, 'utf8');
console.log('prepare-assets done:', html.length, 'chars');
