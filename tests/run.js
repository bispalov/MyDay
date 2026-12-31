// Тесты сайта: node tests/run.js (Playwright + Chromium). Время в браузере подменяется.
const {chromium}=require('playwright'),http=require('http'),fs=require('fs'),path=require('path');
const ROOT=process.env.WWW||path.join(__dirname,'..'),OUT=process.env.OUT||path.join(__dirname,'out');fs.mkdirSync(OUT,{recursive:true});
const MT={'.html':'text/html','.js':'text/javascript','.json':'application/json','.png':'image/png','.mp3':'audio/mpeg'};
const srv=http.createServer((q,s)=>{let p=path.join(ROOT,decodeURIComponent(q.url.split('?')[0]));if(p.endsWith('/'))p+='index.html';fs.readFile(p,(e,d)=>{s.writeHead(e?404:200,{'Content-Type':MT[path.extname(p)]||'application/octet-stream'});s.end(d)})});
let fails=0;const ok=(c,m)=>{console.log((c?'✔ ':'✘ ')+m);if(!c)fails++};
const SET={lang:'ru',tour:false,ready:true,pillsOn:true,slots:[{id:'m',tm:'08:00',days:[1,1,1,1,1,1,1]},{id:'d',tm:'14:00',days:[0,0,1,0,1,0,1]},{id:'e',tm:'20:00',days:[1,1,1,1,1,1,1]}],
  evs:[{id:'a',i:'🍲',t:'Обед',tm:'13:00',days:[1,1,1,1,1,1,1]}],kin:[{n:'Сын',p:'+380000000000'}],missNote:'Записка'};
(async()=>{
  await new Promise(r=>srv.listen(0,r));const U='http://localhost:'+srv.address().port+'/index.html',b=await chromium.launch({args:['--use-fake-ui-for-media-stream','--use-fake-device-for-media-stream']});
  const errs=[];
  // Открыть приложение в заданный момент (31.12.2026 — четверг)
  async function open(time,set,store={},vp={width:390,height:844}){const c=await b.newContext({viewport:vp,serviceWorkers:'block',timezoneId:'Europe/Kyiv',locale:'ru-RU'}),p=await c.newPage();p.on('pageerror',e=>errs.push(e.message));
    await p.clock.install({time:new Date(time)});await p.addInitScript(([s,o])=>{if(localStorage.getItem('t'))return;localStorage.setItem('t','1');if(s)localStorage.setItem('md.set',JSON.stringify(s));for(const k in o)localStorage.setItem('md.'+k,JSON.stringify(o[k]))},[set,store]);await p.goto(U);await p.clock.runFor(300);return p}
  const tx=p=>p.innerText('#main'),scr=p=>p.evaluate(()=>scr),D='2026-12-31T',tap=async(p,s)=>{await p.locator('button',{hasText:s}).first().click();await p.clock.runFor(100)};
  const M=(h,m=0)=>+new Date(2026,11,31,h,m);const TZ='+02:00';
  // Части независимы и идут одновременно
  const main=async()=>{let p,x;
  p=await open(D+'10:20:00'+TZ,SET,{log:{'2026-12-31':{m:{s:'ok',at:+new Date(D+'08:15:00'+TZ)}}}});
  x=await tx(p);ok(/Четверг/.test(x)&&/31 декабря/.test(x)&&/Выпито в 8:15/.test(x)&&/не нужны/.test(x)&&/Обед в 13:00/.test(x)&&/Дневные таблетки в 14:00/.test(x),'главный: день, выпито, дальше');await p.screenshot({path:OUT+'/main.png'});
  await tap(p,'Выпито');x=await tx(p);ok(/уже выпиты в 8:15/.test(x)&&/Второй раз пить нельзя/.test(x)&&!/Таблетки выпиты/.test(x),'повторный приём: «уже выпиты», кнопки отметки нет');await p.screenshot({path:OUT+'/pills.png'});
  // напоминание открывается само
  await p.evaluate(()=>go('main'));await p.clock.runFor(3.7*3600e3);ok(await scr(p)==='rem'&&/Пора принять дневные/.test(await tx(p))&&/Четверг, День/.test(await tx(p)),'14:00: экран напоминания сам');await p.screenshot({path:OUT+'/rem.png'});
  await tap(p,'через 10 минут');ok(await scr(p)==='main','отложить → главный');await p.clock.runFor(5*60e3);ok(await scr(p)==='main','до конца 10 минут не мешает');await p.clock.runFor(6*60e3);ok(await scr(p)==='rem','через 10 минут — снова');
  await p.click('#taken');ok(await scr(p)==='done'&&/Дневные таблетки выпиты/.test(await tx(p))&&/в 20:00|20:00/.test(await tx(p)),'отметка сделана');await p.screenshot({path:OUT+'/done.png'});
  await tap(p,'Отменить');ok(await p.evaluate(()=>!mark('2026-12-31','d')),'отмена случайного нажатия');
  // нет отметки
  await p.clock.runFor(60*60e3);await p.evaluate(()=>go('main'));ok(/Не отмечено/.test(await tx(p))&&!/Пора принять/.test(await tx(p)),'после окна: «не отмечено», а не «пора»');
  await tap(p,'Не отмечено');ok(await scr(p)==='ask','экран «посмотрите в таблетницу»');await p.screenshot({path:OUT+'/ask.png'});
  await tap(p,'Таблетки лежат');x=await tx(p);ok(await scr(p)==='left'&&/Пока не пейте/.test(x)&&/Записка/.test(x),'лежат → не пейте, спросите');await p.screenshot({path:OUT+'/left.png'});
  await tap(p,'Исправить');await tap(p,'Пусто');ok(await scr(p)==='done'&&/Больше пить не нужно/.test(await tx(p)),'пусто → больше не нужно');
  await p.evaluate(()=>go('main'));await p.click('#markB');await p.click('[data-a=walk]');await p.click('#actGo');await p.clock.runFor(100);x=await tx(p);ok(/Записано: Прогулка/.test(x)&&/✓ Прогулка/.test(x)&&/Обед/.test(x)&&/пусто/.test(x),'дела дня');await p.screenshot({path:OUT+'/day.png'});
  await p.locator('.ev',{hasText:'✓ Прогулка'}).click();await tap(p,'Удалить');ok(!/✓ Прогулка/.test(await tx(p)),'запись удалена');
  // настройки: удержание
  await p.evaluate(()=>go('main'));await p.click('#gear');ok(await scr(p)==='main','короткое нажатие ⚙️ не открывает настройки');
  await p.hover('#gear');await p.mouse.down();await p.clock.runFor(3100);await p.mouse.up();ok(await scr(p)==='set','удержание 3 с открывает');await p.screenshot({path:OUT+'/set.png'});
  // напоминание не перебивает настройки, назад работает
  await p.evaluate(()=>go('s_a'));await p.evaluate(()=>appBack());ok(await scr(p)==='set','«Назад» из раздела');await p.evaluate(()=>appBack());ok(await scr(p)==='main'&&!(await p.evaluate(()=>appBack())),'«Назад» на главном отдаёт управление Android');
  await p.context().close();
  // врач разрешил опоздание
  p=await open(D+'09:00:00'+TZ,{...SET,lateOk:120});await p.evaluate(()=>openSlot('2026-12-31','m'));await tap(p,'Таблетки лежат');ok(await scr(p)==='rem'&&/Можно принять утренние/.test(await tx(p)),'разрешённое опоздание → «можно принять»');
  await p.clock.runFor(70*60e3);ok(/Пока не пейте/.test(await tx(p)),'разрешённое время вышло → «не пейте»');await p.context().close();
  p=await open(D+'11:00:00'+TZ,{...SET,lateOk:120});await p.evaluate(()=>openSlot('2026-12-31','m'));await tap(p,'Таблетки лежат');ok(await scr(p)==='left','опоздание больше разрешённого → «не пейте»');await p.context().close();
  // раньше времени, полночь, «потом»
  p=await open(D+'07:30:00'+TZ,SET);await tap(p,'Утренние таблетки');ok(await scr(p)==='rem'&&/Скоро/.test(await tx(p)),'за час до приёма можно отметить');await p.click('#taken');await p.clock.runFor(45*60e3);ok(await scr(p)==='main'&&await p.evaluate(()=>mark('2026-12-31','m').s==='ok'),'после ранней отметки не напоминает');await p.context().close();
  p=await open(D+'23:55:00'+TZ,{...SET,slots:[{id:'n',tm:'23:50',days:[1,1,1,1,1,1,1]}]});await p.clock.runFor(10*60e3);ok(await scr(p)==='rem'&&/Четверг/.test(await tx(p)),'приём у полуночи: после 0:00 всё ещё за четверг');await p.click('#taken');ok(await p.evaluate(()=>mark('2026-12-31','n').s)==='ok','отметка записана на вчера');await p.context().close();
  };
  const first=async()=>{let p,x;
  // первый запуск: настройка по шагам
  p=await open(D+'15:00:00'+TZ,null);const next=async()=>{await p.click('#wNext');await p.clock.runFor(50)},wh=()=>p.innerText('#main h2');
  ok(await scr(p)==='wiz'&&/Шаг 1 из 6/.test(await tx(p)),'первый запуск открывает настройку');await tap(p,'English');ok(/Step 1 of 6/.test(await tx(p)),'язык меняется сразу');await tap(p,'Русский');await p.screenshot({path:OUT+'/wiz1.png'});
  await next();await tap(p,'Крупный');ok(await p.evaluate(()=>set.txt)==='l','вид');await tap(p,'Обычный');await p.screenshot({path:OUT+'/wiz2.png'});await next();ok(/Таблетки/.test(await wh()),'шаг «Таблетки»');await p.screenshot({path:OUT+'/wiz3.png'});
  await tap(p,'Утро 8:00');await p.fill('#sTm','09:15');await tap(p,'Сохранить');ok(await scr(p)==='wiz'&&/9:15/.test(await tx(p)),'правка времени возвращает в настройку');
  await p.locator('button[aria-label="вторник, День"]').click();await next();ok(/Как напоминать/.test(await wh()),'шаг «Как напоминать»');await p.click('#tryB');ok(await scr(p)==='rem','проба из настройки');await p.click('#taken');ok(await scr(p)==='wiz'&&/Шаг 4/.test(await tx(p)),'после пробы — на том же шаге');await p.evaluate(()=>appBack());ok(/Шаг 3/.test(await tx(p)),'«Назад» — на шаг назад');await next();await next();
  await p.fill('#wN','Сын');await p.fill('#wP','+380000000000');await next();x=await tx(p);ok(/Утро 9:15/.test(x)&&/День 14:00\s+Вт/.test(x)&&/Сын/.test(x),'итог');await p.screenshot({path:OUT+'/wiz6.png'});ok(await p.evaluate(()=>!set.pillsOn),'до «Готово» напоминания выключены');
  await next();x=await tx(p);ok(await scr(p)==='main'&&!/Не отмечено/.test(x)&&/Вечерние таблетки в 20:00/.test(x)&&!/настройте/.test(x),'в день настройки не спрашивает про уже прошедшее');
  await p.reload();await p.clock.runFor(300);ok(await scr(p)==='main','второй раз сама не открывается');
  // повтор из ⚙️ ничего не стирает
  const s0=await p.evaluate(()=>{setMark('2026-12-31','e','ok');return JSON.stringify([set.slots,set.kin,set.pillsOn,log])});await p.evaluate(()=>go('set'));await tap(p,'Настройка по шагам');for(let i=0;i<6;i++)await next();ok(await scr(p)==='main'&&s0===await p.evaluate(()=>JSON.stringify([set.slots,set.kin,set.pillsOn,log])),'повтор настройки сохраняет расписание и отметки');await p.context().close();
  p=await open(D+'15:00:00'+TZ,null);await p.click('#closeW');x=await tx(p);ok(/настройте таблетки/.test(x)&&!/Утренние/.test(x),'настройку закрыли: приложение ничего не выдумывает');await tap(p,'настройте');ok(await scr(p)==='wiz','плитка открывает настройку');await p.context().close();

  };
  const backup=async()=>{let p,x;
  // копия данных
  const PNG='data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
  p=await open(D+'07:50:00'+TZ,SET);await p.evaluate(async u=>{await DB.set('voice','data:audio/webm;base64,AAAA');await DB.set('ph.m',u);await DB.set('d1',u);set.al.own=1;setMark('2026-12-30','m','ok');dlog['2026-12-30']=[{k:'photo',tm:'10:00',ph:'d1'}];LS.set('day',dlog);save();go('s_d')},PNG);await p.screenshot({path:OUT+'/backup.png'});
  const load=async(pp,file)=>{const fc=pp.waitForEvent('filechooser');await pp.evaluate(()=>filePick());await(await fc).setFiles(file);await pp.waitForTimeout(150)},apply=async pp=>{await pp.click('#bYes');await pp.waitForTimeout(250);await pp.clock.runFor(100)};
  const dl=p.waitForEvent('download');await p.click('#bSave');const bf=path.join(OUT,'copy.json');const dw=await dl;await dw.saveAs(bf);const J=JSON.parse(fs.readFileSync(bf,'utf8'));ok(/^myday-backup-2026-12-31-0750\.json$/.test(dw.suggestedFilename())&&J.app==='myday'&&Object.keys(J.files).length===3,'копия сохранена, с фото и голосом');
  // тот же телефон: отметка, сделанная после копии, не теряется
  await p.clock.runFor(20*60e3);await p.evaluate(()=>{setMark('2026-12-31','m','ok');set.missNote='x';save();go('s_d')});await load(p,bf);ok(/останутся/.test(await p.innerText('#modal')),'копия узнаёт свой телефон');await p.screenshot({path:OUT+'/restore.png'});await apply(p);
  ok(await p.evaluate(()=>mark('2026-12-31','m').s==='ok'&&set.missNote==='Записка'&&mark('2026-12-30','m').s==='ok')&&/Выпито/.test(await tx(p)),'свой телефон: отметка «выпито» после копии осталась');
  const raw=J=>({name:'a.json',mimeType:'application/json',buffer:Buffer.from(typeof J==='string'?J:JSON.stringify(J))});
  const before=await p.evaluate(()=>JSON.stringify([set,log]));for(const [n,bad] of [['не JSON','hello'],['чужое приложение',{...J,app:'seesay'}],['без расписания',{...J,set:{...J.set,slots:[]}}],['испорченное время',{...J,set:{...J.set,slots:[{id:'m',tm:'99:00',days:[1,1,1,1,1,1,1]}]}}]]){await load(p,raw(bad));ok(await p.evaluate(()=>$('#modal').hidden)&&before===await p.evaluate(()=>JSON.stringify([set,log])),'отказ: '+n)}
  await p.context().close();
  // новый телефон в 8:10: приём 8:00 могли уже выпить — только «посмотрите в таблетницу»
  p=await open(D+'08:10:00'+TZ,null);const fc=p.waitForEvent('filechooser');await tap(p,'Есть копия данных');await(await fc).setFiles(bf);await p.waitForTimeout(150);ok(/заменятся/.test(await p.innerText('#modal')),'чужой телефон: предупреждение о замене');await apply(p);
  x=await tx(p);ok(await scr(p)==='main'&&/Не отмечено/.test(x)&&!/Пора принять/.test(x),'новый телефон: «не отмечено», а не «пора»');await p.clock.runFor(60e3);ok(await scr(p)==='main','напоминание «пора» само не открылось');
  ok(await p.evaluate(async()=>await DB.get('ph.m')&&await DB.get('d1')&&/^data:audio/.test(await DB.get('voice'))&&set.al.own===1&&dlog['2026-12-30'].length===1),'фото, голос и записи на месте');
  await tap(p,'Не отмечено');await tap(p,'Таблетки лежат');ok(await scr(p)==='rem'&&/Можно принять/.test(await tx(p)),'лежат, обычное время не вышло → можно принять');await p.clock.runFor(25*60e3);ok(/Пока не пейте/.test(await tx(p)),'время вышло → «пока не пейте»');
  await p.evaluate(()=>go('main'));await p.clock.runFor(5.5*3600e3);ok(await scr(p)==='rem'&&/Пора принять дневные/.test(await tx(p)),'следующий приём напоминается как обычно');
  await load(p,raw({...J,set:{...J.set,missNote:'<img src=x onerror=alert(1)>',kin:'x',evs:[{id:'../',t:'z',tm:'1'}],al:null,fill:null,theme:'zz'},log:{x:1,'2026-12-29':{m:{s:'hack'}}},day:7,files:{'voice':'http://x',zz:'q'}}));await apply(p);ok(await p.evaluate(()=>set.theme==='dark'&&set.kin.length===0&&set.evs.length===0&&set.al.own===0&&!log['2026-12-29'].m),'лишнее и непонятное из файла отброшено');await p.context().close();

  };
  const tour=async()=>{let p,x;
  // обучение
  p=await open(D+'10:20:00'+TZ,{...SET,tour:true},{log:{'2026-12-31':{m:{s:'ok',at:M(8,15)}}}});await p.clock.runFor(1200);ok(/Показать, как здесь/.test(await p.innerText('#tourBox')),'обучение предлагается');await p.screenshot({path:OUT+'/tour0.png'});await tap(p,'Да, показать');await p.clock.runFor(100);
  ok(/1 \/ 7/.test(await p.innerText('#tourBox')),'шаг 1 из 7');await p.screenshot({path:OUT+'/tour1.png'});await p.mouse.click(200,420);ok(await scr(p)==='main','нажатие мимо окна ничего не делает');for(let i=0;i<5;i++)await p.click('#tNext');await p.clock.runFor(60);await p.screenshot({path:OUT+'/tour5.png'});await p.evaluate(()=>appBack());ok(!(await p.$('#tourBox'))&&await scr(p)==='main','«Назад» закрывает обучение');
  await p.evaluate(()=>go('day'));await p.clock.runFor(1200);await tap(p,'Не сейчас');await p.evaluate(()=>go('main'));await p.clock.runFor(1500);ok(!(await p.$('#tourBox')),'второй раз не предлагается');
  await p.evaluate(()=>go('s_t'));await p.screenshot({path:OUT+'/lessons.png'});const les=await p.$$eval('[data-l]',a=>a.map(x=>x.dataset.l));ok(les.length===10&&!les.includes('s_c'),'список уроков на сайте');
  const lg0=await p.evaluate(()=>JSON.stringify(log));for(const s of les){await p.evaluate(()=>go('s_t'));await p.click(`[data-l=${s}]`);await p.clock.runFor(60);const n=await p.evaluate(()=>TOUR.st.length),tot=await p.evaluate(s=>TOURS[s].length,s),oob=await p.evaluate(async()=>{const o=[];while(TOUR){tourPlace();tourPlace();const r=$('#tourBox').getBoundingClientRect(),e=tq(TOUR.st[TOUR.i][0]).getBoundingClientRect();if(r.top<0||r.bottom>innerHeight+1||r.right>innerWidth||e.bottom<0||e.top>innerHeight)o.push(TOUR.i);$('#tNext').click()}return o});ok(n===tot&&!oob.length,'урок '+s+': '+n+' из '+tot+(oob.length?' вне экрана: '+oob:''))}
  ok(lg0===await p.evaluate(()=>JSON.stringify(log)),'обучение не меняет отметки');
  await p.evaluate(()=>{go('main');tourStart('main')});await p.clock.fastForward(3.7*3600e3);await p.clock.runFor(6000);ok(await scr(p)==='rem'&&!(await p.$('#tourBox')),'напоминание закрывает обучение');await p.evaluate(()=>{LS.set('tour',{});go('main')});await p.clock.runFor(1500);ok(!(await p.$('#tourBox')),'пока таблетки не отмечены, обучение не предлагается');await p.context().close();
  };
  // «Отметить»: дела, проверки, списки
  const marks=async()=>{let p,x;const T0=async(pp,id)=>pp.locator(`[data-a=${id}]`).innerText();
  p=await open(D+'10:00:00'+TZ,SET,{log:{'2026-12-31':{m:{s:'ok',at:M(8,5)}}},day:{'2026-12-30':[{k:'iron',tm:'18:40'},{k:'eat',tm:'13:00'}]}});await p.click('#markB');x=await tx(p);await p.screenshot({path:OUT+'/mark.png'});
  ok(/давно: вчера в 18:40/.test(await T0(p,'iron'))&&/вчера в 13:00/.test(await T0(p,'eat'))&&!/давно/.test(await T0(p,'eat'))&&/не отмечено/.test(await T0(p,'door'))&&/Перед сном/.test(x)&&!/Вода/.test(x),'плитки показывают последний раз (записи версии 2 тоже)');
  await p.click('[data-a=iron]');x=await tx(p);ok(/давно. Проверьте ещё раз/i.test(x)&&await p.evaluate(()=>!dlog['2026-12-31']),'посмотреть ≠ отметить');await p.screenshot({path:OUT+'/act.png'});ok(!(await p.$('#actPh')),'фото не предлагается, пока не включено');
  await p.click('#actGo');x=await tx(p);ok(await scr(p)==='day'&&/Записано: Утюг выключен/.test(x)&&/✓ Утюг выключен/.test(x),'после отметки — список за сегодня');await p.screenshot({path:OUT+'/marked.png'});await p.click('#undoB');ok(await scr(p)==='main'&&await p.evaluate(()=>!dlog['2026-12-31']),'отмена');
  await p.evaluate(()=>{act('iron').star=1;act('light').star=1;lst('bed').star=1;act('door').ph=1;save();go('main')});await p.click('[data-a=iron]');await p.click('#actGo');await p.evaluate(()=>go('main'));await p.clock.runFor(20*60e3+6000);ok(/✓ 20 мин назад/.test(await T0(p,'iron')),'время на главном обновляется само');await p.screenshot({path:OUT+'/main3.png'});
  await p.click('[data-a=iron]');await p.evaluate(()=>appBack());ok(await scr(p)==='main','«Назад» с карточки — туда, откуда пришли');await p.clock.runFor(1.7*3600e3);ok(/сегодня в 10:00/.test(await T0(p,'iron'))&&!/давно/.test(await T0(p,'iron')),'через два часа ещё свежая');
  // список: старые отметки не засчитываются, снять отметку можно, дверь с фото
  await p.click('[data-a=bed]');x=await tx(p);ok(await scr(p)==='list'&&!(await p.$('#takeC'))&&/Осталось: 5/.test(x)&&/было: сегодня в 10:00/.test(x),'список начинается заново');for(const a of ['stove','iron','window'])await p.click(`[data-a=${a}]`);ok(/Осталось: 2/.test(await tx(p)),'строка отмечается одним нажатием');await p.screenshot({path:OUT+'/list.png'});await p.click('[data-a=iron]');ok(/Осталось: 3/.test(await tx(p)),'повторное нажатие снимает');ok(/сегодня в 10:00/.test(await T0(p,'iron')),'прежняя отметка осталась');await p.click('[data-a=iron]');
  await p.click('[data-a=door]');ok(await scr(p)==='act'&&!!(await p.$('#actPh')),'дело с фото открывает карточку');const fc=p.waitForEvent('filechooser');await p.click('#actPh');await(await fc).setFiles(path.join(__dirname,'../icon-192.png'));await p.waitForTimeout(400);ok(await scr(p)==='list'&&/Осталось: 1/.test(await tx(p)),'после фото — обратно в список');
  await p.click('[data-a=light]');x=await tx(p);ok(/Всё отмечено в 12:0/.test(x)&&await p.evaluate(()=>dlog['2026-12-31'].filter(e=>e.k==='bed').length===1),'всё отмечено — одна запись списка');await p.screenshot({path:OUT+'/listdone.png'});await p.clock.runFor(10e3);await p.click('[data-a=light]');ok(await p.evaluate(()=>!dlog['2026-12-31'].some(e=>e.k==='bed')),'сняли пункт — запись списка убрана');await p.click('[data-a=light]');
  await p.evaluate(()=>go('main'));await p.click('[data-a=bed]');ok(/Всё отмечено/.test(await tx(p)),'открыли снова: видно, что уже проверено');await tap(p,'Проверить заново');ok(/Осталось: 5/.test(await tx(p)),'проверить заново');
  await p.evaluate(()=>go('act',{id:'door'}));await p.waitForTimeout(100);ok(await p.evaluate(()=>/^data:image/.test($('.pic').src)),'фото двери видно в карточке');await p.screenshot({path:OUT+'/actph.png'});await p.clock.runFor(2000);
  await p.evaluate(()=>go('main'));await p.clock.runFor(2.05*3600e3);ok(await scr(p)==='rem','напоминание о таблетках важнее');await p.click('#taken');await p.evaluate(()=>go('main'));await p.clock.runFor(1.2*3600e3);ok(/давно: сегодня/.test(await T0(p,'iron')),'через три часа — «давно»');
  // свои дела и списки
  await p.evaluate(()=>go('s_l'));await p.screenshot({path:OUT+'/s_l.png'});await p.click('#aAdd');await p.fill('#aN','Свет в ванной выключен');await tap(p,'1 час');await tap(p,'На главном экране');ok(await p.evaluate(()=>!arg.D.star)&&/уже три/.test(await p.innerText('#toast')),'на главном не больше трёх');ok(await p.inputValue('#aN')==='Свет в ванной выключен','название не теряется');await p.screenshot({path:OUT+'/acte.png'});await p.click('#aSave');
  await tap(p,'Добавить список');await p.fill('#aN','Перед дачей');await p.click('[data-a=door]');await p.locator('.opt',{hasText:'Свет в ванной'}).click();await p.click('[data-a=water]');await p.screenshot({path:OUT+'/liste.png'});await p.click('#aSave');ok(await p.evaluate(()=>{const l=set.lists[2];return l.t==='Перед дачей'&&l.acts[0]==='door'&&l.acts.length===3&&act(l.acts[1]).old===1}),'свой список в своём порядке');
  const bt=await p.evaluate(async()=>{putLog(set.acts.at(-1));const t=await backupText(),o=backupParse(t);return[(z=>z(o.set.acts)===z(set.acts))(q=>JSON.stringify(q.map(a=>Object.entries(a).sort()))),o.set.lists.length===3&&o.set.lists[2].t==='Перед дачей',JSON.stringify(o.day)===JSON.stringify(dlog)]});ok(bt.every(Boolean),'копия хранит дела, списки и записи '+bt);
  await p.locator('.opt',{hasText:'Свет в ванной'}).first().click();await tap(p,'Удалить');await p.locator('#modal button',{hasText:'Удалить'}).click();ok(await p.evaluate(()=>set.lists[2].acts.length===2),'удалённое дело ушло из списков');await p.evaluate(()=>go('day'));ok(/✓ Свет в ванной выключен/.test(await tx(p)),'старая запись сохранила название');
  const o2=await p.evaluate(async()=>{const o=JSON.parse(await backupText());delete o.set.acts;delete o.set.lists;const q=backupParse(JSON.stringify(o));return q.set.acts.length===12&&q.set.lists.length===2&&!q.set.acts.some(a=>a.star)});ok(o2,'копия версии 2 загружается с обычными делами');await p.context().close();
  };
  // «Взять с собой» и сигнал перед делом
  const take=async()=>{let p,x;const doc={id:'v',i:'🩺',t:'Врач',tm:'12:00',days:[1,1,1,1,1,1,1],al:60,tk:1,th:['docs']},eat={id:'a',i:'🍲',t:'Обед',tm:'13:00',days:[1,1,1,1,1,1,1]},okm={'2026-12-31':{m:{s:'ok',at:M(8,5)}}};
  // настройки версии 3 без новых полей
  p=await open(D+'08:20:00'+TZ,{...SET,lists:[{id:'bed',i:'🌙',acts:['stove'],on:1,star:0},{id:'out',i:'🧥',acts:['stove','iron'],on:1,star:1}]},{log:okm});await p.click('[data-a=out]');x=await tx(p);
  ok(/Взять с собой/.test(x)&&/Кошелёк/.test(x)&&/Ключи/.test(x)&&/Телефон/.test(x)&&!/Очки/.test(x)&&/Осталось: 3/.test(x),'«Перед выходом»: все вещи одной карточкой (настройки версии 3)');await p.screenshot({path:OUT+'/take.png'});
  await p.click('#takeB');ok(/Осталось: 2/.test(await tx(p))&&/Всё взято, 8:2/.test(await tx(p)),'одно нажатие на все вещи');await p.screenshot({path:OUT+'/taken.png'});await tap(p,'Отменить');ok(/Осталось: 3/.test(await tx(p)),'можно отменить');await p.click('#takeB');await p.click('[data-a=stove]');await p.click('[data-a=iron]');ok(/Всё отмечено/.test(await tx(p)),'список закончен');
  // вещь со своим фото и копия
  await p.evaluate(()=>go('s_l'));await p.click('#tAdd');await p.fill('#aN','Трость');const fc=p.waitForEvent('filechooser');await p.locator('button',{hasText:'🖼'}).first().click();await(await fc).setFiles(path.join(__dirname,'../icon-192.png'));await p.waitForTimeout(400);ok(await p.inputValue('#aN')==='Трость','название не теряется после фото');await p.screenshot({path:OUT+'/thing.png'});await p.click('#aSave');await p.waitForTimeout(150);
  await p.evaluate(()=>go('list',{id:'bed'}));await p.evaluate(()=>{runOf(lst('out'),true);go('list',{id:'out'})});await p.waitForTimeout(150);ok(await p.evaluate(()=>/Трость/.test($('.take').innerText)&&!!$('.take img')),'своё фото вещи в карточке');await p.screenshot({path:OUT+'/takeph.png'});
  const bt=await p.evaluate(async()=>{set.evs.push({id:'v',i:'🩺',t:'Врач',tm:'12:00',days:[1,1,1,1,1,1,1],al:60,tk:1,th:['docs']});const t=await backupText(),o=backupParse(t),J=JSON.parse(t),v=o.set.evs.find(e=>e.id==='v'),h=set.things.at(-1);const d=JSON.parse(t);delete d.set.things;d.set.lists.forEach(l=>delete l.take);d.set.evs.forEach(e=>{delete e.al;delete e.tk;delete e.th});const q=backupParse(JSON.stringify(d));
    return[o.set.things.length===7&&o.set.things.at(-1).t==='Трость',Object.keys(J.files).includes('th.'+h.id),Object.keys(o.files).includes('th.'+h.id),v.al===60&&v.tk===1&&v.th[0]==='docs',o.set.lists[1].take===1&&!o.set.lists[0].take,q.set.things.length===6&&q.set.lists[1].take===1&&!q.set.lists[0].take&&!q.set.evs.at(-1).al]});ok(bt.every(Boolean),'копия: вещи, фото, сигналы; копия версии 3 тоже '+bt);await p.context().close();
  // сигнал за час до дела
  p=await open(D+'10:55:00'+TZ,{...SET,evs:[eat,doc]},{log:okm});ok(await scr(p)==='main'&&!/Скоро/.test(await tx(p)),'до сигнала тихо');await p.clock.runFor(5.2*60e3);x=await tx(p);
  ok(await scr(p)==='evr'&&/Скоро: Врач/.test(x)&&/сегодня в 12:00/.test(x)&&/Документы/.test(x)&&/Ключи/.test(x)&&!/Зонт/.test(x),'за час: экран с делом и вещами, и только для него');await p.screenshot({path:OUT+'/evr.png'});
  await tap(p,'через 10 минут');ok(await scr(p)==='main'&&/Скоро: Врач/.test(await tx(p)),'отложено, плитка на главном');await p.screenshot({path:OUT+'/main4.png'});await p.clock.runFor(8*60e3);ok(await scr(p)==='main','не мешает раньше времени');await p.clock.runFor(3*60e3);ok(await scr(p)==='evr','через 10 минут снова');
  await p.click('#takeB');x=await tx(p);ok(await scr(p)==='list'&&/Всё взято/.test(x)&&/Осталось: 5/.test(x),'взято → сразу проверки перед выходом, вещи второй раз не спрашивает');await p.evaluate(()=>go('main'));await p.clock.runFor(15*60e3);ok(await scr(p)==='main'&&!/Скоро/.test(await tx(p)),'сигнал больше не повторяется');
  await p.evaluate(()=>go('event',{id:'v'}));await p.screenshot({path:OUT+'/event4.png',fullPage:true});await tap(p,'Сохранить');ok(await p.evaluate(()=>!Object.keys(evd).length),'дело изменили — сигнал снова нужен');await p.context().close();
  // без вещей и без сигнала
  p=await open(D+'11:30:00'+TZ,{...SET,evs:[{...doc,tk:0}]},{log:okm});await p.clock.runFor(2000);ok(await scr(p)==='evr'&&!(await p.$('#takeC')),'дело без вещей');await p.click('#evOk');ok(await scr(p)==='main','«Понятно»');await p.context().close();
  p=await open(D+'11:30:00'+TZ,{...SET,evs:[{...doc,al:0}]},{log:okm});await p.clock.runFor(60e3);ok(await scr(p)==='main'&&!/Скоро/.test(await tx(p)),'без сигнала ничего не открывается');await p.context().close();
  // таблетки важнее
  p=await open(D+'13:58:00'+TZ,{...SET,evs:[{...doc,tm:'14:59'}]},{log:okm});await p.clock.runFor(70e3);ok(await scr(p)==='evr','дело в 14:59');await p.clock.runFor(70e3);ok(await scr(p)==='rem','14:00: таблетки закрывают экран дела');await p.clock.runFor(5*60e3);ok(await scr(p)==='rem','дело не перекрывает таблетки');await p.click('#taken');ok(await scr(p)==='done','таблетки отмечены');await p.evaluate(()=>go('main'));ok(/Скоро: Врач/.test(await tx(p)),'дело не потерялось');await p.context().close();
  // дело сразу после полуночи
  p=await open(D+'23:45:00'+TZ,{...SET,pillsOn:false,evs:[{...doc,tm:'00:30',days:[0,0,0,0,0,1,0]}]},{});await p.clock.runFor(2000);x=await tx(p);ok(await scr(p)==='evr'&&/1 января в 0:30/.test(x),'дело после полуночи: '+x.slice(0,50).replace(/\n/g,' '));await p.context().close();
  };
  // после отметки — сам на главный экран
  const back=async()=>{let p=await open(D+'14:00:30'+TZ,SET,{log:{'2026-12-31':{m:{s:'ok',at:M(8,5)}}}});await p.evaluate(()=>go('rem',{k:'2026-12-31',id:'d'}));await p.click('#taken');ok(await scr(p)==='done','отметка → «выпито»');
  await p.clock.runFor(12e3);ok(await scr(p)==='done','12 секунд экран стоит');await p.locator('#main h2').click();await p.clock.runFor(12e3);ok(await scr(p)==='done','касание продлевает паузу');
  await p.evaluate(()=>modal(h('p','','x')));await p.clock.runFor(40e3);ok(await scr(p)==='done','открытое окно не закрывается само');await p.evaluate(()=>closeModal());await p.clock.runFor(16e3);
  ok(await scr(p)==='main'&&await p.evaluate(()=>mark('2026-12-31','d').s==='ok'),'сам вернулся на главный, отметка на месте');
  await p.evaluate(()=>go('done',{k:'2026-12-31',id:'d'}));await p.clock.runFor(5e3);await p.evaluate(()=>go('day'));await p.clock.runFor(30e3);ok(await scr(p)==='day','ушёл с экрана раньше — ничего не перекидывает');await p.context().close()};
  // своё фото таблеток: прямо на шаге настройки и в приёме
  const photo=async()=>{let p,x;p=await open(D+'08:10:00'+TZ,SET,{});await p.evaluate(()=>{go('set');go('wiz');WZ.n=2;render()});ok(!(await p.$('[data-ph]')),'таблетница: фото не нужны');await tap(p,'Своё фото');ok(await p.locator('[data-ph]').count()===3&&/Утро 8:00/.test(await p.innerText('[data-ph=m]')),'«Своё фото» → сразу карточки приёмов');await p.screenshot({path:OUT+'/wizph0.png'});
  const cap=[];for(const[s,b]of[['m','Снять'],['e','Выбрать']]){const fc=p.waitForEvent('filechooser');await p.locator(`[data-ph=${s}] button`,{hasText:b}).click();const c=await fc;cap.push(await c.element().getAttribute('capture'));await c.setFiles(path.join(__dirname,'../icon-192.png'));await p.waitForFunction(s=>!$(`[data-ph=${s}] img`).hidden,s)}ok(cap[0]==='environment'&&cap[1]===null,'«Снять» — камера, «Выбрать» — готовые снимки');await p.screenshot({path:OUT+'/wizph.png'});
  await p.evaluate(()=>render());await p.waitForFunction(()=>!$('[data-ph=m] img').hidden);await p.locator('[data-ph=e] button',{hasText:'Убрать'}).click();await p.waitForFunction(()=>$('[data-ph=e] img').hidden);ok(await p.evaluate(async()=>!!(await DB.get('ph.m'))&&!(await DB.get('ph.e'))),'фото сохранено, лишнее убрано');
  await p.evaluate(()=>go('slot',{id:'e'}));await p.fill('#sName','Ужин');const fc=p.waitForEvent('filechooser');await p.locator('[data-ph=e] button',{hasText:'Выбрать'}).click();await(await fc).setFiles(path.join(__dirname,'../icon-192.png'));await p.waitForFunction(()=>!$('[data-ph=e] img').hidden);ok(await p.inputValue('#sName')==='Ужин','название приёма не теряется после фото');
  await p.evaluate(()=>{WZ=null;go('rem',{k:'2026-12-31',id:'m'})});await p.waitForFunction(()=>$('#main img.pic')&&!$('#main img.pic').hidden);ok(true,'напоминание показывает своё фото');await p.context().close()};
  const hist=async()=>{let p,x;
  // история и её правка
  p=await open(D+'10:00:00'+TZ,SET,{log:{'2026-12-29':{_p:[{id:'m',tm:'08:00'}],m:{s:'empty',at:1}},'2026-12-30':{_p:[{id:'m',tm:'08:00'}]}}});await p.evaluate(()=>go('s_h'));x=await tx(p);ok(/▢ пусто/.test(x)&&/\?/.test(x),'история: пусто и неизвестно');await p.locator('.grid button').nth(2).click();await tap(p,'Выпито');ok(await p.evaluate(()=>Object.keys(log).length>=3),'правка истории');await p.screenshot({path:OUT+'/history.png'});
  // проба, голос близкого
  await p.evaluate(()=>go('s_a'));await p.screenshot({path:OUT+'/alerts.png'});await tap(p,'Попробовать');const n0=await p.evaluate(()=>JSON.stringify(log));await p.click('#taken');ok(await scr(p)==='s_a'&&n0===await p.evaluate(()=>JSON.stringify(log)),'проба не меняет отметки');
  await tap(p,'Записать голос');await p.locator('#modal button').first().click();await p.waitForTimeout(400);await p.clock.runFor(500);await p.locator('#modal button').first().click();await p.waitForTimeout(500);await p.clock.runFor(100);ok(await p.evaluate(async()=>/^data:audio/.test(await DB.get('voice')||'')&&set.al.own===1),'голос близкого записан');
  await p.evaluate(()=>{go('event',{})});await tap(p,'Врач');await tap(p,'Один раз');await tap(p,'Сохранить');ok(await p.evaluate(()=>set.evs.length===2&&set.evs[1].date==='2026-12-31'),'дело на одну дату');await p.context().close();
  };
  const layout=async()=>{let p,x;
  // вёрстка: все экраны, три языка, узкий экран, крупный текст
  const bad=[];await Promise.all(['uk','ru','en'].flatMap(l=>[[240,'m'],[240,'xl'],[360,'xl'],[390,'m']].map(async([w,txt])=>{const p=await open(D+'14:05:00'+TZ,{...SET,lang:l,txt,theme:w===360?'light':'dark',fill:{on:true,day:4,tm:'10:00'},evs:[...SET.evs,{id:'v',i:'🩺',t:'Лікар',tm:'15:00',days:[1,1,1,1,1,1,1],al:60,tk:1,th:['docs','umbrella']}]},{rung:'2026-12-31|d|0',day:{'2026-12-31':[{k:'iron',tm:'9:00'.padStart(5,'0')},{k:'light',tm:'13:50'}]},log:{'2026-12-31':{m:{s:'ok',at:+new Date(D+'08:15:00'+TZ)}}}},{width:w,height:700});
    for(const [s,a] of [['main'],['pills'],['rem',{k:'2026-12-31',id:'d'}],['done',{k:'2026-12-31',id:'m'}],['day'],['week'],['help'],['wiz0'],['wiz1'],['wiz2'],['wiz3'],['wiz4'],['wiz5'],['s_d'],['s_t'],['TOUR'],['mark'],['act',{id:'iron'}],['list',{id:'bed'}],['s_l'],['acte',{id:'iron'}],['liste',{id:'bed'}],['LISTOUT'],['thing',{id:'wallet'}],['evr',{k:'2026-12-31',id:'v'}],['event',{id:'v'}],['set'],['s_p'],['slot',{id:'m'}],['PHOTO'],['s_a'],['s_e'],['event',{}],['s_k'],['s_m'],['s_h'],['s_v'],['s_i'],['ASK'],['LEFT']]){
      const r=await p.evaluate(([s,a])=>{if(s==='ASK'){snz={};log['2026-12-31']={e:{s:'ok',at:1}};set.rep=1;const m=sorted()[0];go('ask',{k:'2026-12-31',id:'m'})}else if(s==='LEFT'){setMark('2026-12-31','m','left');go('left',{k:'2026-12-31',id:'m'})}else if(/^wiz/.test(s)){go('set');go('wiz');WZ.n=+s[3];render()}else if(s==='TOUR'){lesson('main');$('#tNext').click()}else if(s==='PHOTO'){set.src='photo';go('s_p');$('[data-ph=m] .quiet').hidden=false;fitWords()}else if(s==='LISTOUT')go('list',{id:'out'});else go(s,a);
        const W=innerWidth,o=[];if(document.documentElement.scrollWidth>W||$('#main').scrollWidth>$('#main').clientWidth)o.push('scroll');document.querySelectorAll('header *,#main *,#bar *,#tourBox *').forEach(e=>{if(e.closest('svg')||e.tagName==='OPTION'||e.hidden||e.id==='hold')return;const q=e.getBoundingClientRect();if(q.width&&(q.right>W+1||q.left<-1))o.push(e.tagName+':'+e.textContent.slice(0,20));if(e.tagName==='BUTTON'&&e.scrollWidth>e.clientWidth+2)o.push('btn:'+e.textContent.slice(0,24))});const w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);while(w.nextNode()){const n=w.currentNode;if(n.parentElement.offsetParent&&!/SCRIPT|STYLE/.test(n.parentElement.tagName)&&broken(n))o.push('слово: '+n.data.slice(0,30))}return[scr,o.slice(0,3)]},[s,a]);
      const want=s==='ASK'?'ask':s==='LEFT'?'left':s==='TOUR'?'main':s==='LISTOUT'?'list':s==='PHOTO'?'s_p':s.replace(/^wiz\d/,'wiz');if(r[0]!==want)bad.push(l+w+txt+' '+s+'→'+r[0]);if(r[1].length)bad.push(l+w+txt+' '+s+': '+r[1].join(' | '));
      if(w===240&&txt==='xl'&&l==='uk'||w===360&&l==='en')await p.screenshot({path:OUT+`/v-${l}${w}-${s}.png`})}
    await p.context().close()})));
  ok(!bad.length,'вёрстка 240–390, 3 языка, размер текста 1 и 1,3: '+bad.length+'\n  '+bad.slice(0,40).join('\n  '));
  };
  await Promise.all([main,first,backup,tour,marks,take,back,photo,hist,layout].map(f=>f()));
  ok(!errs.length,'нет ошибок JS '+[...new Set(errs)].join('; '));
  // состав файлов и версии
  const R=f=>fs.readFileSync(path.join(__dirname,'..',f),'utf8'),v=R('index.html').match(/APP_VERSION=(\d+)/)[1];ok(R('sw.js').includes("'myday-v"+v+"'")&&R('CHANGELOG.md').includes('## v'+v+'\n'),'версии совпадают: v'+v);
  const keys=(o,q='')=>Object.entries(o).flatMap(([k,x])=>x&&typeof x==='object'&&!Array.isArray(x)?keys(x,q+k+'.'):[q+k]);const TT=new Function(R('texts.js')+R('help.js')+';return [T,HELP]')();ok(['ru','en'].every(l=>keys(TT[0][l]).join()===keys(TT[0].uk).join()&&TT[1][l].length===TT[1].uk.length&&TT[1][l].every((a,i)=>a.length===TT[1].uk[i].length)),'тексты и справка есть на всех языках');
  await b.close();srv.close();console.log(fails?'ОШИБОК: '+fails:'Всё в порядке');process.exit(fails?1:0)
})().catch(e=>{console.error(e);process.exit(1)});
