// Справжній APK в емуляторі: будильник, показ поверх блокування, відмітка, тиша після неї, перезапуск телефона.
const { execSync } = require('child_process');
const sh = c => { try { return execSync('adb shell ' + JSON.stringify(c), { encoding: 'utf8', timeout: 60000 }) } catch (e) { return String(e.stdout || '') + String(e.message) } };
const wait = ms => new Promise(r => setTimeout(r, ms)), PK = 'io.github.bispalov.myday';
let bad = 0; const log = (ok, n, v) => { console.log((ok ? ' OK ' : ' FAIL ') + n + ' ' + (v === undefined ? '' : JSON.stringify(v))); if (!ok) bad++ };
let ws, id = 0; const wq = new Map();
async function connect() {
  for (let t = 0; t < 30; t++) { try {
    const pid = sh('pidof ' + PK).trim(); execSync('adb forward tcp:9222 localabstract:webview_devtools_remote_' + pid);
    const l = await (await fetch('http://localhost:9222/json')).json(), p = l.find(x => x.type === 'page'); if (!p) throw 0;
    ws = new WebSocket(p.webSocketDebuggerUrl); await new Promise((r, n) => { ws.onopen = r; ws.onerror = n });
    ws.onmessage = m => { const j = JSON.parse(m.data); if (wq.has(j.id)) { wq.get(j.id)(j.result); wq.delete(j.id) } }; return } catch (_) { await wait(2000) } }
  throw new Error('WebView недоступний');
}
const ev = (s, g) => new Promise((ok, no) => { const i = ++id; const t = setTimeout(() => no(new Error('timeout ' + s.slice(0, 40))), 40000); wq.set(i, r => { clearTimeout(t); r.exceptionDetails ? no(new Error(JSON.stringify(r.exceptionDetails).slice(0, 300))) : ok(r.result.value) }); ws.send(JSON.stringify({ id: i, method: 'Runtime.evaluate', params: { expression: s, awaitPromise: true, returnByValue: true, userGesture: !!g } })) });
const top = () => sh('dumpsys activity activities | grep -i topResumedActivity'), locked = () => /mKeyguardShowing=true|isStatusBarKeyguard=true|KeyguardShowing=true/i.test(sh('dumpsys window | grep -i keyguard')), awake = () => /mWakefulness=Awake/.test(sh('dumpsys power | grep mWakefulness'));
// Прийом через stepMin хвилин від «зараз» за годинником емулятора
const setup = m => `(()=>{const n=new Date(Date.now()+${m}*60000);log={};snz={};Object.assign(set,{lang:'uk',ready:true,tour:false,pillsOn:true,rep:3,al:{pic:1,mel:1,voice:0,own:0,vib:1,light:0},slots:[{id:'m',tm:pad(n.getHours())+':'+pad(n.getMinutes()),days:[1,1,1,1,1,1,1],since:0}]});save();saveLog();go('main');return set.slots[0].tm+' '+new Date()})()`;
(async () => {
  await connect(); log(await ev('!!window.NATIVE&&S.main&&scr==="wiz"'), 'app started with the setup');
  log(true, 'checks', await ev('NATIVE.plugin.checks()'));
  log((await ev('NATIVE.plugin.getInfo()')).versionCode >= 1, 'version');
  // 1) застосунок згорнуто, екран заблоковано
  sh('locksettings set-disabled false'); log(true, 'slot', await ev(setup(2)));
  await wait(1500); const al = sh('dumpsys alarm').split('\n').filter(l => l.includes(PK)); log(al.some(l => /Alarm\{/.test(l)), 'alarm is set', al.slice(0, 4).map(l => l.trim().slice(0, 110)));
  sh('input keyevent 3'); await wait(1500); sh('input keyevent 26'); await wait(3000); log(!awake(), 'screen off'); ws.close();
  let rang = false; for (let i = 0; i < 75 && !rang; i++) { await wait(2000); rang = /AlertService/.test(sh('dumpsys activity services ' + PK)) }
  log(rang, 'alert service rings'); await wait(6000);
  log(awake(), 'screen woke up'); log(new RegExp(PK).test(top()), 'app is on top', top().trim().slice(0, 160)); log(true, 'keyguard', locked());
  // между кругами сигнала есть пауза — смотрим несколько раз
  let snd = '', seen = []; for (let i = 0; i < 12 && !snd; i++) { const l = sh('dumpsys audio').split('\n').filter(l => /AudioPlaybackConfiguration/.test(l)); seen = l; snd = l.find(l => /state:started/.test(l) && /USAGE_ALARM/.test(l)) || ''; if (!snd) await wait(700) }
  log(!!snd, 'plays as alarm', (snd ? [snd] : seen).map(l => l.trim().slice(0, 230)));
  execSync('adb exec-out screencap -p > e2e-lock.png');
  await connect(); log(await ev('scr') === 'rem', 'reminder screen', await ev('scr+" "+document.querySelector("#main").innerText.slice(0,80)')); log(await ev('document.visibilityState') === 'visible', 'visible over lock');
  // 2) відмітка: тиша, сповіщення зникло, наступний сигнал — завтра
  const box = await ev('(()=>{const r=document.querySelector("#taken").getBoundingClientRect(),d=devicePixelRatio;return[(r.x+r.width/2)*d,(r.y+r.height/2)*d]})()');
  const off = await ev('[window.screenY||0,outerHeight,innerHeight]'); log(true, 'tap at', [box, off]);
  await ev('document.querySelector("#taken").dispatchEvent(new PointerEvent("pointerdown",{bubbles:true}));document.querySelector("#taken").click()'); await wait(2000);
  log(await ev('scr') === 'done', 'marked'); log(!/ServiceRecord.*AlertService/.test(sh('dumpsys activity services ' + PK)), 'service stopped');
  log(!/NotificationRecord.*myday/.test(sh('dumpsys notification --noredact | grep NotificationRecord')), 'notification removed');
  // 3) перезапуск процесу: будильник живе без застосунку
  log(true, 'slot 2', await ev(setup(2))); ws.close(); sh('input keyevent 3'); await wait(1000); const p0 = sh('pidof ' + PK).trim(), k = sh('run-as ' + PK + ' kill -9 ' + p0); await wait(1000); const p1 = sh('pidof ' + PK).trim();
  // система може одразу підняти процес знову (вже без сторінки) — важливо, що старого немає
  log(!!p0 && p0 !== p1, 'process killed', [p0, p1, k.trim().slice(0, 200)]);
  rang = false; for (let i = 0; i < 75 && !rang; i++) { await wait(2000); rang = /AlertService/.test(sh('dumpsys activity services ' + PK)) } log(rang, 'rings after process death');
  await wait(3000); log(/NotificationRecord.*myday/.test(sh('dumpsys notification --noredact | grep NotificationRecord')), 'notification shown');
  sh('am start -n ' + PK + '/.MainActivity'); await wait(8000); await connect(); log(await ev('scr') === 'rem', 'opens on the reminder', await ev('scr'));
  // 4) відкласти: сигнал замовк
  await ev('document.querySelector("#snzB button").click()'); await wait(1500); log(await ev('scr') === 'main' && !/ServiceRecord.*AlertService/.test(sh('dumpsys activity services ' + PK)), 'snooze silences');
  // 4б) справа під час таблеток: окреме сповіщення, екран таблеток лишається; після відмітки — сама справа з речами
  log(true, 'slot 3 + event', await ev(setup(2))); await ev('(()=>{const n=new Date(Date.now()+18*60000);set.evs=[{id:"v",i:"🩺",t:"Лікар",tm:pad(n.getHours())+":"+pad(n.getMinutes()),days:[1,1,1,1,1,1,1],al:15,tk:1,th:[]}];evd={};evRung={};save()})()');
  ws.close(); sh('input keyevent 3'); await wait(1000); sh('input keyevent 26'); const nts = () => [...new Set([...sh('dumpsys notification --noredact | grep NotificationRecord').matchAll(/NotificationRecord\(.*?pkg=io\.github\.bispalov\.myday .*?id=(\d+)/g)].map(m => m[1]))].filter(x => x !== '2147483647').sort().join(); // без зведення групи, яке додає сам Android
  // 7 — таблетки, 8 — справа
  let two = '', t7 = 0, t8 = 0; for (let i = 0; i < 110 && !(t7 && t8); i++) { await wait(2000); two = nts(); if (/7/.test(two)) t7 = t7 || Date.now(); if (/8/.test(two)) t8 = Date.now() } log(two === '7,8' && t8 - t7 > 20000, 'event notification next to the pills', [two, (t8 - t7) / 1000]); await wait(8000);
  await connect(); log(await ev('scr') === 'rem', 'pills stay on top', await ev('scr')); await ev('document.querySelector("#taken").click()'); await wait(1500);
  log(!nts(), 'both notifications removed'); await ev('go("main")'); await wait(6000); log(await ev('scr') === 'evr' && await ev('!!document.querySelector("#takeB")'), 'then the event with things', await ev('scr'));
  await ev('document.querySelector("#takeB").click()'); await wait(1500); log(await ev('scr') === 'list' && !/ServiceRecord.*AlertService/.test(sh('dumpsys activity services ' + PK)), 'taken, silent');
  // 4в) тиск: сигнал із заблокованим екраном, запис, друк
  log(true, 'pressure', await ev('(()=>{const n=new Date(Date.now()+120000);set.pillsOn=false;set.evs=[];evd={};evRung={};mlog=[];set.ms=[{id:"bp",on:1,tms:[pad(n.getHours())+":"+pad(n.getMinutes())],days:[1,1,1,1,1,1,1],two:0,lim:[0,0,0,0],note:"",since:0}];save();go("main");return set.ms[0].tms[0]})()'));
  ws.close(); sh('input keyevent 3'); await wait(1000); sh('input keyevent 26'); rang = false; for (let i = 0; i < 75 && !rang; i++) { await wait(2000); rang = /AlertService/.test(sh('dumpsys activity services ' + PK)) } log(rang, 'pressure alarm rings'); await wait(8000);
  await connect(); log(await ev('scr') === 'msr', 'pressure reminder', await ev('scr'));
  // «Починаю»: тиша, потім один м’який сигнал із погашеним екраном, який змовкає сам
  const svc = () => /ServiceRecord.*AlertService/.test(sh('dumpsys activity services ' + PK));
  await ev('document.querySelector("#goB").click()'); await wait(1500); log(!svc() && await ev('!!document.querySelector(".cnt")'), 'started: silent countdown');
  // екран не гасне довше за дві хвилини після сигналу, а після запису гасне за своїм часом.
  // Поки DevTools підключено, WebView сам тримає екран — тому на час очікування від’єднуємось
  { const so = sh('settings get system screen_off_timeout').trim(); sh('svc power stayon false'); sh('settings put system screen_off_timeout 15000'); const keep = () => /WindowManager/.test(sh('dumpsys power | grep SCREEN_BRIGHT'));
    await ev('(()=>{const g=Object.values(gos)[0];g.r=Date.now()+240000;saveLog()})()'); const bk = await ev('JSON.stringify([gos,evd])'); ws.close(); await wait(150000); const on = awake(), k1 = keep();
    await connect(); await ev('msClose("bp")'); ws.close(); await wait(3000); const k2 = keep(); await wait(30000); const dark = !awake();
    log(on && k1, 'screen stays on during the countdown', [on, k1]); log(dark && !k2, 'screen turns off after the record', [dark, k2]);
    sh('settings put system screen_off_timeout ' + (+so || 60000)); sh('input keyevent 224'); await wait(1500); await connect(); await ev('[gos,evd]=' + bk + ';LS.set("evd",evd);saveLog()') }
  await ev('(()=>{const g=Object.values(gos)[0];g.a=Date.now();g.r=g.a+45000;saveLog()})()'); ws.close(); sh('input keyevent 3'); await wait(1000); sh('input keyevent 26'); await wait(25000); log(!svc(), 'silent while resting');
  rang = false; for (let i = 0; i < 40 && !rang; i++) { await wait(1500); rang = svc() } log(rang, 'soft signal after the rest'); let quiet = false; for (let i = 0; i < 20 && !quiet; i++) { await wait(1500); quiet = !svc() } log(quiet, 'one round only');
  await connect(); log(await ev('scr') === 'msr' && /Тепер виміряйте/.test(await ev('document.querySelector("#main").innerText')), 'time to measure', await ev('scr')); await ev('document.querySelector("#msPut").click()'); await wait(1500); log(await ev('scr') === 'msi' && !/ServiceRecord.*AlertService/.test(sh('dumpsys activity services ' + PK)), 'typing, silent');
  await ev('(()=>{const k=d=>[...document.querySelectorAll(".keys button")].find(b=>b.textContent===d).click();for(const n of ["135","85","72"]){for(const d of n)k(d);document.querySelector("#msNext").click()}document.querySelector("#msYes").click()})()'); await wait(1000); log(await ev('scr==="msd"&&mlog.length===1&&mlog[0].a===135&&mlog[0].b===85&&mlog[0].p===72'), 'pressure saved');
  sh('svc power stayon true'); sh('input keyevent 224'); await wait(1000); sh('wm dismiss-keyguard'); await wait(1500); await ev('go("msh",{id:"bp"});msPrint("bp",7)'); let pr = ''; for (let i = 0; i < 12 && !/printspooler/.test(pr); i++) { await wait(1500); pr = top() } log(/printspooler/.test(pr), 'print window', pr.trim().slice(0, 160));
  for (let i = 0; i < 5 && !new RegExp(PK).test(top()); i++) { sh('input keyevent 4'); await wait(1500) } log(new RegExp(PK).test(top()), 'back from printing'); await ev('set.pillsOn=true;save()');
  // 5) копія даних: файл у «Завантаженнях» і відновлення з нього
  await ev('go("s_d");backupSave(false)'); await wait(1500); const bk = sh('cat /sdcard/Download/myday-backup-*.json'); let okB = false; try { okB = JSON.parse(bk).app === 'myday' } catch (_) { }
  log(okB, 'backup in Downloads', bk.slice(0, 60)); if (okB) { await ev('backupApply(backupParse(' + JSON.stringify(bk) + '))'); await wait(1000); log(await ev('scr==="s_c"&&set.askTo>0'), 'restored') }
  // 5в) історія: таблиця .ods у «Завантаженнях», починається як zip
  await ev('putLog({id:"walk"});hSave("act",30)'); await wait(1500); const od = sh('ls /sdcard/Download/ | grep ods; head -c 2 /sdcard/Download/myday-act-*.ods'); log(/myday-act-.*\.ods/.test(od) && /PK/.test(od), 'history table in Downloads', od.trim());
  // 5а) «Слова із запису»: служба розпізнавання отримує готовий звук; тиша → відповідь «немає слів», застосунок працює далі. Клавіатура й словники — з APK
  const st = await ev('(async()=>{const c=await NATIVE.plugin.checks();const t=Date.now();let r;try{r="text:"+(await NATIVE.plugin.stt({pcm:btoa("\\0".repeat(64000)),lang:"en-US"})).text}catch(e){r="no:"+(e&&e.message)}return JSON.stringify([c.stt,r,Date.now()-t])})()');
  log(/"(no|text):/.test(String(st)) && await ev('1+1') === 2, 'words from a recording answer', st);
  const lx = await ev('(async()=>{go("main");ntKb();for(let i=0;i<40&&!(LEX[set.lang]||[]).length;i++)await new Promise(r=>setTimeout(r,250));const n=(LEX[set.lang]||[]).length,a=kbSug("мол","nt");arg.end=1;go("main");return JSON.stringify([n,a])})()');
  log(JSON.parse(lx)[0] > 1000, 'word hints in the APK', lx);
  // 5б) фото прийому: «Зняти» — камера, «Вибрати» — готові знімки
  ws.close(); sh('svc power stayon true'); sh('input keyevent 224'); await wait(1000); sh('wm dismiss-keyguard'); await wait(1500); sh('am start -n ' + PK + '/.MainActivity'); await wait(4000); await connect(); log(awake() && new RegExp(PK).test(top()), 'unlocked, app on top', [awake(), locked(), top().trim().slice(0, 120)]);
  for (const [n, re] of [[0, /camera/i], [1, /documentsui|photopicker|photos|gallery|media/i]]) {
    await ev('set.src="photo";set.lang="uk";go("s_p")'); await wait(500); ev('document.querySelectorAll("[data-ph] .row button")[' + n + '].click()', true).catch(() => {});
    let a = ''; for (let i = 0; i < 12 && !re.test(a); i++) { await wait(1500); a = top() } log(re.test(a), n ? 'choose opens pictures' : 'take opens the camera', a.trim().slice(0, 160));
    for (let i = 0; i < 5 && !new RegExp(PK).test(top()); i++) { sh('input keyevent 4'); await wait(1500) } log(new RegExp(PK).test(top()), 'back in the app') }
  await ev('set.src="box";save()');
  // 5в) віджет: додати кнопкою, вигляд, дотик, оновлення після відмітки й саме за часом
  const ui = () => { sh('uiautomator dump /sdcard/u.xml'); return sh('cat /sdcard/u.xml') }, find = (x, re) => { for (const m of x.matchAll(/<node [^>]*>/g)) { const t = (m[0].match(/ text="([^"]*)"/) || [])[1] || (m[0].match(/content-desc="([^"]*)"/) || [])[1] || '', b = m[0].match(/bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/); if (b && re.test(t)) return { t, x: (+b[1] + +b[3]) / 2, y: (+b[2] + +b[4]) / 2, b: b.slice(1).map(Number) } } return null };
  const texts = x => [...x.matchAll(/ text="([^"]+)"/g)].map(m => m[1]).slice(0, 25), tap = q => q && sh('input tap ' + Math.round(q.x) + ' ' + Math.round(q.y));
  // головний екран може відкритися на іншій сторінці — гортаємо до віджета
  const W = sh('wm size').match(/(\d+)x(\d+)/).slice(1).map(Number), home = async () => { sh('input keyevent 3'); await wait(2500); let x = ui(); for (let i = 0; i < 3 && !find(x, /Таблетки$|Зараз нагадувань немає/); i++) { sh(`input swipe ${Math.round(W[0] * .85)} ${Math.round(W[1] * .5)} ${Math.round(W[0] * .15)} ${Math.round(W[1] * .5)} 200`); await wait(2000); x = ui() } return x };
  const wset = m => `(()=>{const n=new Date(Date.now()+${m}*60000),q=new Date(Date.now()-60000),T=d=>pad(d.getHours())+':'+pad(d.getMinutes());log={};snz={};evd={};evRung={};mlog=[];Object.assign(set,{pillsOn:true,rep:1,askTo:0,evs:[],slots:[{id:'m',tm:T(n),days:[1,1,1,1,1,1,1],since:0}],ms:set.ms.map(x=>({...x,on:x.id==='bp'?1:0,since:0,tms:[T(q)],days:[1,1,1,1,1,1,1]}))});save();saveLog();go('main');return T(n)})()`;
  log(true, 'widget slot', await ev(wset(-3))); await ev('go("s_w")'); await wait(1000); log((await ev('NATIVE.plugin.widget({add:false})')).can, 'launcher can pin'); await ev('document.querySelector("#wAdd").click()'); await wait(3000);
  let x = ui(), ad = find(x, /^add to home|^add$|додати на/i); log(!!ad, 'pin dialog', texts(x)); execSync('adb exec-out screencap -p > e2e-pin.png'); tap(ad); await wait(3000);
  log((await ev('NATIVE.plugin.widget({add:false})')).n === 1, 'widget added'); x = await home();
  log(!!find(x, /^\d+:\d\d Таблетки$/) && !!find(x, /Пора прийняти/) && !!find(x, /Тиск|Ще: 1/), 'widget shows pills and pressure', texts(x)); const wb = find(x, /^\d+:\d\d Таблетки$/); execSync('adb exec-out screencap -p > e2e-widget.png');
  tap(wb); await wait(4000); log(new RegExp(PK).test(top()) && await ev('scr') === 'rem', 'tap opens the reminder', await ev('scr')); await ev('document.querySelector("#taken").click()'); await wait(1000);
  x = await home(); log(!find(x, /Пора прийняти/) && !!find(x, /Тиск/), 'marked pills disappear', texts(x));
  // відкладено: «до …» на віджеті
  await ev(wset(-1)); await ev('openSlot(key(new Date()),"m");document.querySelector("#snzB button").click()'); await wait(1500); x = await home(); log(!!find(x, /^Відкладено до \d+:\d\d$/) && !find(x, /Пора прийняти/), 'postponed on the widget', texts(x)); execSync('adb exec-out screencap -p > e2e-widget7.png');
  // час настає без застосунку на екрані: «Далі» → «Пора»
  log(true, 'widget slot 2', await ev(wset(2))); await ev('NATIVE.plugin.stopAlert()'); await wait(1500); x = ui(); log(!find(x, /Пора прийняти/), 'not due yet', texts(x)); let due = false; for (let i = 0; i < 40 && !due; i++) { await wait(4000); if (new RegExp(PK).test(top())) { await ev('hush()').catch(() => {}); await home() } due = !!find(ui(), /Пора прийняти/) } log(due, 'becomes due by itself');
  // немає відмітки — просить подивитися в таблетницю; сьогодні, якщо за північ не перейшли
  await ev('hush();log={};set.ms.forEach(q=>q.on=0);set.slots=[{id:"m",tm:"00:00",days:[1,1,1,1,1,1,1],since:0},{id:"e",tm:"23:59",days:[1,1,1,1,1,1,1],since:0}];save()'); await wait(1500); x = await home();
  if (await ev('new Date().getHours()*60+new Date().getMinutes()>32&&new Date().getHours()<23')) log(!!find(x, /Перевірте таблетницю/) && !find(x, /Пора прийняти/), 'no mark asks to look', texts(x)); execSync('adb exec-out screencap -p > e2e-widget2.png');
  // вищий віджет (як на звичайному телефоні): обидва рядки
  const dn = +sh('wm density').match(/(\d+)/)[1]; await ev(wset(-3)); await ev('hush()'); ws.close(); sh('wm density ' + Math.round(dn * .78)); await wait(6000); x = await home(); log(!!find(x, /^\d+:\d\d Таблетки$/) && !!find(x, /Тиск$/), 'both lines on a taller widget', [dn, W, texts(x)]); execSync('adb exec-out screencap -p > e2e-widget3.png');
  // прозоре тло: без нього й напівпрозоре
  sh('wm density reset'); await wait(4000); sh('am start -n ' + PK + '/.MainActivity'); await wait(6000); await connect();
  for (const g of ['100', '30']) { await ev(`set.wbg='${g}';save()`); await wait(1500); x = await home(); log(!!find(x, /^\d+:\d\d Таблетки$/), 'widget transparency ' + g, texts(x)); execSync('adb exec-out screencap -p > e2e-widget' + (g === '100' ? 4 : 5) + '.png') }
  {
  // екран як у звичайного телефона (360×800 dp): «Велика година» більша за бічну, рядок таблеток лишається; розтягнутий віджет — більше рядків
  const W0 = W.slice(), phone = async v => { await ev(`set.wbg="0";set.wv="${v}";save()`); await wait(1500); return home() }, shot = n => execSync('adb exec-out screencap -p > e2e-wv' + n + '.png');
  const box = (x, id) => { const m = x.match(new RegExp('resource-id="[^"]*:id/' + id + '"[^>]*?bounds="\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]"')); return m && m.slice(1).map(Number) }, rows = x => texts(x).filter(t => /^\d+:\d\d \D/.test(t)).length, hgt = b => b ? b[3] - b[1] : 0;
  ws.close(); sh('wm size 720x1600'); sh('wm density 320'); W[0] = 720; W[1] = 1600; await wait(6000); sh('am start -n ' + PK + '/.MainActivity'); await wait(6000); await connect();
  x = await phone('side'); shot(1); const s1 = box(x, 'w_time'), r1 = box(x, 'w_root'); x = await phone('big'); shot(2); const b1 = box(x, 'b_time');
  log(hgt(b1) > hgt(s1) && !!find(x, /^\d+:\d\d Таблетки$/), 'large time is larger, pills stay', [s1, b1, r1, texts(x)]); log(rows(x) >= 2, 'large time leaves room for two lines');
  // дотик: година — «Годинник», дата — «Календар», решта — застосунок; вимкнено — усюди застосунок
  const hit = async (id, n) => { const q = box(await home(), id); tap(q && { x: (q[0] + q[2]) / 2, y: (q[1] + q[3]) / 2 }); await wait(4000); const t = top().trim().slice(0, 170); return [t, n.test(t)] };
  for (const v of ['side', 'big']) { await phone(v); const p = v === 'big' ? 'b_' : 'w_'; for (const [id, re] of [['time', /clock/i], ['dbox', /calendar/i]]) { const r = await hit(p + id, re); log(r[1], v + ': ' + id + ' opens the phone app', r[0]) } }
  { const r = await hit('w_list', new RegExp(PK)); log(r[1], 'a line opens the app', r[0]); await ev('set.wtp=0;save()'); await wait(1500); for (const id of ['b_time', 'b_dbox']) { const r = await hit(id, new RegExp(PK)); log(r[1], id + ' opens the app when off', r[0]) } await ev('set.wtp=1;save()'); await wait(1500); await home() }
  const pull = async (x0, y0, x1, y1) => { const r = box(ui(), 'w_root'); sh(`input swipe ${r[0] + 60} ${r[1] + 30} ${r[0] + 60} ${r[1] + 30} 1500`); await wait(1500); sh(`input swipe ${x0(r)} ${y0(r)} ${x1(r)} ${y1(r)} 1500`); await wait(2000); return home() };
  const mid = r => (r[0] + r[2]) >> 1, low = r => (r[1] + r[3]) >> 1;
  x = await pull(mid, r => r[3] + 8, mid, r => r[3] + 420); shot(3); const r2 = box(x, 'w_root'); log(hgt(r2) <= hgt(r1) || rows(x) >= 2, 'taller: more lines', [r1, r2, box(x, 'b_time'), texts(x)]);
  x = await pull(r => r[2] + 8, low, r => r[2] - 170, low); shot(4); const r3 = box(x, 'w_root'), b3 = box(x, 'b_time'); log(r3[2] - r3[0] >= r2[2] - r2[0] || hgt(b3) < hgt(box(x, 'w_root')) && b3[2] - b3[0] < b1[2] - b1[0] + 200, 'narrower: still fits', [r3, b3, texts(x)]);
  sh('wm size reset'); sh('wm density reset'); W[0] = W0[0]; W[1] = W0[1]; await wait(5000); sh('am start -n ' + PK + '/.MainActivity'); await wait(6000); await connect(); await ev('set.wv="side";save()'); }
  // найдовша назва дня поруч із великою годиною
  await ev('L().wd=Array(7).fill("Понедельник");set.wbg="0";save()'); await wait(1500); x = await home(); const dy = find(x, /^ПОНЕДЕЛЬНИК$/i), tm = find(x, /^\d+:\d\d$/); log(!!dy && !!tm && dy.b[2] <= tm.b[0], 'long weekday next to the time', [dy && dy.b, tm && tm.b]); execSync('adb exec-out screencap -p > e2e-widget6.png');
  ws.close();
  sh('wm density reset'); await wait(4000); sh('am start -n ' + PK + '/.MainActivity'); await wait(6000); await connect();
  await ev('set.pillsOn=true;log={};set.slots[0].tm="03:00";set.ms.forEach(q=>q.on=0);save();hush()'); sh('am start -n ' + PK + '/.MainActivity'); await wait(3000);
  // 6) великий системний шрифт: слова не рвуться по літерах, кнопки не роздуваються
  for (const z of ['1.3', '2.0']) { ws.close(); sh('settings put system font_scale ' + z); sh('am force-stop ' + PK); await wait(1000); sh('am start -n ' + PK + '/.MainActivity'); await wait(8000); await connect();
    for (let i = 0; i < 20 && !(await ev('innerWidth')); i++) await wait(1000);
    const bad = await ev(`(()=>{const p=document.createElement('p');p.style.fontSize='100px';document.body.append(p);const o=['zoom '+getComputedStyle(p).fontSize+' ts '+getComputedStyle(document.documentElement).getPropertyValue('--ts')+' w '+innerWidth];p.remove();let n=0;
      const chk=s=>{document.querySelectorAll('#main button,#bar button,header h1').forEach(e=>{if(!e.offsetParent)return;const r=e.getBoundingClientRect(),w=document.createTreeWalker(e,4);let cut=0;while(w.nextNode())if(broken(w.currentNode))cut=1;if(cut||e.classList.contains('sel')&&r.height>150||r.right>innerWidth+1){n++;o.push(s+': '+e.textContent.slice(0,24)+' h'+Math.round(r.height)+' f'+getComputedStyle(e).fontSize)}})};
      set.lang='ru';set.pillsOn=true;go('set');go('wiz');for(let i=0;i<6;i++){WZ.n=i;render();chk('wiz'+i)}WZ=null;['main','pills','day','mark','s_l','s_tk','s_m','s_ms','s_p','s_a','s_e','s_v','set'].forEach(s=>{go(s);chk(s)});go('list',{id:'out'});chk('list');go('set');go('wiz');WZ.n=2;render();return[n].concat(o.slice(0,14))})()`);
    log(!bad[0], 'font scale ' + z, bad); await wait(800); execSync('adb exec-out screencap -p > e2e-font' + z + '.png') }
  sh('settings put system font_scale 1.0');
  log(!/FATAL EXCEPTION/.test(execSync('adb logcat -d', { encoding: 'utf8', maxBuffer: 1e9 })), 'no crashes');
  console.log('DONE bad=' + bad); process.exit(bad ? 1 : 0);
})().catch(e => { console.log('FATAL', e.message); process.exit(1) });
