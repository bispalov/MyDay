// Версия кэша. При каждом изменении файлов приложения увеличивайте число вместе с APP_VERSION.
const V = 'myday-v29';
const BASE = new URL('./', self.location).pathname, PAGE = BASE + 'index.html', CN = V + ':' + BASE,
      F = ['', 'index.html', 'texts.js', 'words.js', 'lex/uk.txt', 'lex/ru.txt', 'lex/en.txt', 'help.js', 'chime.mp3', 'manifest.json', 'icon-192.png', 'icon-512.png'].map(f => BASE + f);
// Удаляем только свои старые кэши: на том же адресе живут другие приложения.
const isOld = k => k !== CN && k.startsWith('myday-') && k.endsWith(':' + BASE);
self.addEventListener('install', e => e.waitUntil(caches.open(CN).then(c => c.addAll(F.map(u => new Request(u, { cache: 'reload' })))).then(() => self.skipWaiting())));
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(k => Promise.all(k.filter(isOld).map(x => caches.delete(x)))).then(() => self.clients.claim())));
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET') return;
  const url = new URL(e.request.url);
  if (url.origin !== self.location.origin || !url.pathname.startsWith(BASE)) return;
  e.respondWith(caches.open(CN).then(c => c.match(e.request, { ignoreSearch: true }).then(r => r || fetch(e.request).catch(() => c.match(PAGE).then(p => p || Response.error())))));
});
