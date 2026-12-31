// APK-частина в браузері: Capacitor підмінено заглушкою. (cd app && npm ci && node build-www.js) && node tests/native-test.js
const {chromium}=require('playwright'),http=require('http'),fs=require('fs'),path=require('path');
const WWW=path.join(__dirname,'../app/www');
const STUB=`window.__c=[];window.__pend={};window.__chk={notif:true,exact:true,fsi:true,bat:false,vol:.7};window.__can=false;window.__L={};
window.Capacitor={isNativePlatform:()=>true,registerPlugin:n=>new Proxy({},{get:(_,m)=>(...a)=>{__c.push([n,m,a[0]]);
if(m==='getSupportedLanguages')return Promise.resolve({languages:['uk-UA']});if(m==='getInfo')return Promise.resolve({versionCode:1});if(m==='checks')return Promise.resolve(__chk);
if(m==='pending'){const p=__pend;__pend={};return Promise.resolve(p)}if(m==='canInstall')return Promise.resolve({allowed:__can});if(m==='addListener'){__L[a[0]]=a[1];return Promise.resolve({remove(){}})}
if(m==='downloadApk')return Promise.resolve({path:'/u.apk'});return Promise.resolve({})}})};`;
const srv=http.createServer((q,s)=>{const u=q.url.split('?')[0];if(u==='/capacitor.js'){s.writeHead(200,{'Content-Type':'text/javascript'});return s.end(STUB)}const p=path.join(WWW,u);fs.readFile(p,(e,d)=>{s.writeHead(e?404:200,{'Content-Type':{'.html':'text/html','.js':'text/javascript'}[path.extname(p)]||'application/octet-stream'});s.end(d)})});
let fails=0;const ok=(c,m)=>{console.log((c?'✔ ':'✘ ')+m);if(!c)fails++};
(async()=>{await new Promise(r=>srv.listen(0,r));const b=await chromium.launch(),c=await b.newContext({viewport:{width:390,height:844},timezoneId:'Europe/Kyiv'}),p=await c.newPage(),errs=[];p.on('pageerror',e=>errs.push(e.message));
  let rel={tag_name:'v2',body:'Новое',assets:[{name:'MyDay-v2.apk',browser_download_url:'https://x/MyDay-v2.apk'}]};await p.route('https://api.github.com/**',r=>r.fulfill({json:rel}));
  await p.clock.install({time:new Date('2026-12-31T08:12:00+02:00')});
  await p.addInitScript(()=>{if(!localStorage.getItem('md.set'))localStorage.setItem('md.set',JSON.stringify({lang:'ru',tour:false,ready:true,pillsOn:true,updAuto:false,slots:[{id:'m',tm:'08:00',days:[1,1,1,1,1,1,1]},{id:'e',tm:'20:00',days:[1,1,1,1,1,1,1]}],kin:[{n:'A',p:'+38 000'}]}));window.__pend={kind:'slot',date:'2026-12-31',id:'m'}});
  await p.goto('http://localhost:'+srv.address().port+'/index.html');await p.clock.runFor(300);
  const calls=m=>p.evaluate(m=>__c.filter(x=>x[1]===m).map(x=>x[2]),m),scr=()=>p.evaluate(()=>scr);
  ok(await scr()==='rem','сповіщення відкриває екран нагадування');
  let s=(await calls('sync')).pop(),pl=JSON.parse(s.plan);ok(pl.slots.length===2&&pl.slots[0].t==='Пора принять утренние таблетки'&&pl.slots[0].b[4]==='Откройте: Четверг, Утро'&&pl.rep===3&&pl.ask===30&&pl.test.t,'план для Android: '+pl.slots[0].b[4]);
  await p.click('#taken');await p.clock.runFor(100);s=(await calls('sync')).pop();ok(JSON.parse(s.done).includes('2026-12-31|m')&&(await calls('stopAlert')).length>0,'відмітка → сигнал вимкнено, повторів немає');
  // нагадування за вже відмічений прийом не пропонує пити вдруге
  await p.evaluate(()=>{__pend={kind:'slot',date:'2026-12-31',id:'m'};__L.alarm({})});await p.clock.runFor(200);ok(await scr()==='pills'&&/Второй раз пить нельзя/.test(await p.innerText('#main')),'запізніле сповіщення: «уже выпиты»');
  // сигнал перед справою: у плані, екран зі сповіщення, відмітка, таблетки важливіші
  await p.evaluate(()=>{set.evs=[{id:'v',i:'🩺',t:'Врач',tm:'09:00',days:[1,1,1,1,1,1,1],al:60,tk:1,th:['docs']},{id:'q',i:'🍲',t:'Обед',tm:'13:00',days:[1,1,1,1,1,1,1]}];save();__pend={kind:'ev',date:'2026-12-31',id:'v'};__L.alarm({})});await p.clock.runFor(200);
  s=(await calls('sync')).pop();pl=JSON.parse(s.plan);ok(pl.evs.length===1&&pl.evs[0].al===60&&/^Скоро: Врач, 9:00$/.test(pl.evs[0].t)&&/Кошелёк, Ключи, Телефон, Документы/.test(pl.evs[0].b),'справа в плані Android: '+pl.evs[0].t+' / '+pl.evs[0].b);
  ok(await scr()==='evr'&&/Документы/.test(await p.innerText('#main')),'сповіщення відкриває справу й речі');let n0=(await calls('stopAlert')).length;await p.click('#takeB');await p.clock.runFor(100);s=(await calls('sync')).pop();ok(JSON.parse(s.done).includes('2026-12-31|v')&&(await calls('stopAlert')).length>n0&&await scr()==='list','речі взято → сигнал вимкнено');
  await p.evaluate(()=>{delete evd['2026-12-31|v'];delete log['2026-12-31'];saveLog();__pend={kind:'ev',date:'2026-12-31',id:'v'};__L.alarm({})});await p.clock.runFor(1500);ok(await scr()==='rem','таблетки не відмічено → спершу вони: '+await scr());await p.click('#taken');await p.evaluate(()=>{set.evs=[];save();go('main')});
  await p.evaluate(()=>{speak('Привет')});await p.clock.runFor(100);ok((await calls('speak'))[0].lang==='ru-RU','голос через Android');
  await p.evaluate(()=>callKin());ok((await calls('dial'))[0].phone==='+38000','дзвінок');
  // копия данных через Android
  await p.evaluate(()=>{go('s_d');return backupSave(false)});let sv=(await calls('saveFile'))[0];const bj=Buffer.from(sv.data,'base64').toString('utf8');ok(/^myday-backup-.*\.json$/.test(sv.name)&&JSON.parse(bj).set.lang==='ru','копия → «Загрузки»');await p.evaluate(()=>backupSave(true));ok((await calls('share')).some(z=>/^myday-backup/.test(z.name)&&z.mime==='application/json'),'копию можно отправить');
  await p.evaluate(async t=>{const o=JSON.parse(t);o.set.uid='other';o.log={};o.files={voice:'data:audio/webm;base64,AAAA'};await backupApply(backupParse(JSON.stringify(o)))},bj);await p.clock.runFor(100);s=(await calls('sync')).pop();ok(await scr()==='s_c'&&JSON.parse(s.plan).slots[0].since>+new Date('2026-12-31T08:11:00+02:00')&&(await calls('saveVoice')).length===1,'після відновлення: перевірка дозволів, минулий прийом не сигналить');
  await p.evaluate(()=>go('s_c'));await p.clock.runFor(100);let x=await p.innerText('#main');ok(/Уведомления/.test(x)&&/нужно разрешить/.test(x),'перевірка дозволів');await p.locator('.opt',{hasText:'батареи'}).click();ok((await calls('fix'))[0].what==='bat','кнопка дозволу');
  await p.locator('button',{hasText:'через 15 секунд'}).click();ok((await calls('test')).some(z=>z.sec===15),'пробний сигнал');
  await p.evaluate(()=>{__chk={notif:false,exact:true,vol:1};go('main');chk()});await p.clock.runFor(200);ok(/могут не прийти/.test(await p.innerText('#main')),'немає сповіщень → попередження на головному');
  await p.evaluate(()=>{__pend={kind:'fill'};set.fill={on:true,day:4,tm:'08:00',done:''};__L.alarm({})});await p.clock.runFor(200);ok(/наполнить таблетницу/.test(await p.innerText('#modal')),'нагадування наповнити таблетницю');await p.evaluate(()=>closeModal());
  await p.evaluate(()=>updCheck(true));await p.waitForSelector('#updGo');await p.clock.runFor(100);await p.click('#updGo');await p.waitForTimeout(100);ok(/один раз разрешить/.test(await p.innerText('#modal')),'оновлення: спершу дозвіл');await p.click('#updGo');ok((await calls('openInstallSettings')).length===1,'відкрито дозвіл');
  await p.evaluate(()=>{__can=true});await p.click('#updGo');await p.waitForTimeout(200);ok((await calls('install'))[0]?.path==='/u.apk','завантажено і відкрито встановлення');
  const man=fs.readFileSync(path.join(__dirname,'../app/android/app/src/main/AndroidManifest.xml'),'utf8');ok(['USE_EXACT_ALARM','POST_NOTIFICATIONS','USE_FULL_SCREEN_INTENT','RECEIVE_BOOT_COMPLETED','FOREGROUND_SERVICE_MEDIA_PLAYBACK'].every(z=>man.includes('.'+z)),'дозволи в маніфесті');
  ok(!errs.length,'немає помилок JS '+errs.join('; '));await b.close();srv.close();console.log(fails?'ПОМИЛОК: '+fails:'Всё в порядке');process.exit(fails?1:0)})().catch(e=>{console.error(e);process.exit(1)});
