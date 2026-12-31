/* Міст «Мій день» → Android (лише в APK; на сайті цей файл не підключається).
   1) Голос: у WebView Android немає speechSynthesis — підміняємо його системним синтезатором (плагін TextToSpeech).
   2) NATIVE.plugin — нагадування, дозволи, дзвінок, «Поділитися», оновлення (див. MyDayNativePlugin.java). */
(function () {
  const C = window.Capacitor; if (!C || !C.isNativePlatform || !C.isNativePlatform()) return;
  const reg = n => (C.registerPlugin ? C.registerPlugin(n) : C.Plugins[n]);
  const TTS = reg('TextToSpeech');
  // Розмір шрифту з налаштувань телефона. Сам WebView текст не збільшує (setTextZoom 100) — це робить застосунок через --ts, разом із розміткою
  let fs = 1; try { fs = Math.max(1, Number(MyDaySys.fontScale()) || 1) } catch (_) {}
  window.NATIVE = { plugin: reg('MyDayNative'), tts: TTS, fontScale: fs };

  // ---- голос ----
  let queue = [], busy = false, gen = 0;
  const run = async () => {
    if (busy) return; const g = gen; busy = true;
    while (queue.length && g === gen) {
      const u = queue.shift(); try { u.onstart && u.onstart() } catch (_) {}
      try { await TTS.speak({ text: u.text, lang: u.lang || 'uk-UA', rate: u.rate || 1, pitch: u.pitch || 1, volume: 1, category: 'playback' }) } catch (_) {}
      if (g !== gen) break; try { u.onend && u.onend({}) } catch (_) {}
    }
    busy = false; if (g !== gen && queue.length) run();
  };
  class Utt { constructor(t) { this.text = String(t || ''); this.lang = ''; this.rate = 1; this.pitch = 1; this.voice = null; this.onend = null; this.onstart = null; this.onerror = null } }
  let voices = [];
  TTS.getSupportedLanguages().then(r => { voices = (r.languages || []).map(l => ({ lang: l.replace('_', '-'), name: l, localService: true, default: false })) }).catch(() => {});
  const synth = {
    speak(u) { queue.push(u); run() },
    cancel() { gen++; queue = []; busy = false; TTS.stop().catch(() => {}) },
    getVoices() { return voices }, pause() {}, resume() {},
    get speaking() { return busy || queue.length > 0 }, get pending() { return queue.length > 0 }, onvoiceschanged: null,
    addEventListener() {}, removeEventListener() {}
  };
  try { Object.defineProperty(window, 'speechSynthesis', { value: synth, configurable: true }) } catch (_) { window.speechSynthesis = synth }
  window.SpeechSynthesisUtterance = Utt;
})();
