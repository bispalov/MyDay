// Тесты сайта: node tests/run.js (Playwright + Chromium). Время в браузере подменяется.
const {chromium}=require('playwright'),http=require('http'),fs=require('fs'),path=require('path');
const ROOT=process.env.WWW||path.join(__dirname,'..'),OUT=process.env.OUT||path.join(__dirname,'out');fs.mkdirSync(OUT,{recursive:true});
const MT={'.html':'text/html','.js':'text/javascript','.json':'application/json','.png':'image/png','.mp3':'audio/mpeg'};
const srv=http.createServer((q,s)=>{let p=path.join(ROOT,decodeURIComponent(q.url.split('?')[0]));if(p.endsWith('/'))p+='index.html';fs.readFile(p,(e,d)=>{s.writeHead(e?404:200,{'Content-Type':MT[path.extname(p)]||'application/octet-stream'});s.end(d)})});
let fails=0;const ok=(c,m)=>{console.log((c?'✔ ':'✘ ')+m);if(!c)fails++};
const SET={lang:'ru',ready:true,pillsOn:true,slots:[{id:'m',tm:'08:00',days:[1,1,1,1,1,1,1]},{id:'d',tm:'14:00',days:[0,0,1,0,1,0,1]},{id:'e',tm:'20:00',days:[1,1,1,1,1,1,1]}],
  evs:[{id:'a',i:'🍲',t:'Обед',tm:'13:00',days:[1,1,1,1,1,1,1]}],kin:[{n:'Сын',p:'+380000000000'}],missNote:'Записка'};
(async()=>{
  await new Promise(r=>srv.listen(0,r));const U='http://localhost:'+srv.address().port+'/index.html',b=await chromium.launch({args:['--use-fake-ui-for-media-stream','--use-fake-device-for-media-stream']});
  const errs=[];
  // Открыть приложение в заданный момент (31.12.2026 — четверг)
  async function open(time,set,store={},vp={width:390,height:844}){const c=await b.newContext({viewport:vp,serviceWorkers:'block',timezoneId:'Europe/Kyiv',locale:'ru-RU'}),p=await c.newPage();p.on('pageerror',e=>errs.push(e.message));
    await p.clock.install({time:new Date(time)});await p.addInitScript(([s,o])=>{if(localStorage.getItem('t'))return;localStorage.setItem('t','1');if(s)localStorage.setItem('md.set',JSON.stringify(s));for(const k in o)localStorage.setItem('md.'+k,JSON.stringify(o[k]))},[set,store]);await p.goto(U);await p.clock.runFor(300);return p}
  const tx=p=>p.innerText('#main'),scr=p=>p.evaluate(()=>scr),D='2026-12-31T',tap=async(p,s)=>{await p.locator('button',{hasText:s}).first().click();await p.clock.runFor(100)};
  const M=(h,m=0)=>+new Date(2026,11,31,h,m);const TZ='+02:00';
  let p=await open(D+'10:20:00'+TZ,SET,{log:{'2026-12-31':{m:{s:'ok',at:+new Date(D+'08:15:00'+TZ)}}}});
  let x=await tx(p);ok(/Четверг/.test(x)&&/31 декабря/.test(x)&&/Выпито в 8:15/.test(x)&&/не нужны/.test(x)&&/Обед в 13:00/.test(x)&&/Дневные таблетки в 14:00/.test(x),'главный: день, выпито, дальше');await p.screenshot({path:OUT+'/main.png'});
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
  await p.evaluate(()=>go('day'));await p.click('[data-k=walk]');await p.clock.runFor(100);x=await tx(p);ok(/✓ Прогулка/.test(x)&&/Обед/.test(x)&&/пусто/.test(x),'дела дня');await p.screenshot({path:OUT+'/day.png'});
  await tap(p,'✓ Прогулка');await tap(p,'Удалить');ok(!/✓ Прогулка/.test(await tx(p)),'запись удалена');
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
  p=await open(D+'07:30:00'+TZ,SET);await tap(p,'Утренние таблетки');ok(await scr(p)==='rem'&&/Скоро/.test(await tx(p)),'за час до приёма можно отметить');await p.click('#taken');await p.clock.runFor(45*60e3);ok(await scr(p)==='done','после ранней отметки не напоминает');await p.context().close();
  p=await open(D+'23:55:00'+TZ,{...SET,slots:[{id:'n',tm:'23:50',days:[1,1,1,1,1,1,1]}]});await p.clock.runFor(10*60e3);ok(await scr(p)==='rem'&&/Четверг/.test(await tx(p)),'приём у полуночи: после 0:00 всё ещё за четверг');await p.click('#taken');ok(await p.evaluate(()=>mark('2026-12-31','n').s)==='ok','отметка записана на вчера');await p.context().close();
  // первый запуск: до настройки ничего не выдумывает; прошедшие сегодня приёмы не спрашивает
  p=await open(D+'15:00:00'+TZ,null);x=await tx(p);ok(/настройте таблетки/.test(x)&&!/Утренние/.test(x),'до настройки про таблетки молчит');await tap(p,'настройте');await p.screenshot({path:OUT+'/setup.png'});await tap(p,'Настроить таблетки');await p.screenshot({path:OUT+'/schedule.png'});await p.click('#pDone');await p.evaluate(()=>go('main'));x=await tx(p);ok(!/Не отмечено/.test(x)&&/Вечерние таблетки в 20:00/.test(x),'в день настройки не спрашивает про уже прошедшее');await p.context().close();
  // история и её правка
  p=await open(D+'10:00:00'+TZ,SET,{log:{'2026-12-29':{_p:[{id:'m',tm:'08:00'}],m:{s:'empty',at:1}},'2026-12-30':{_p:[{id:'m',tm:'08:00'}]}}});await p.evaluate(()=>go('s_h'));x=await tx(p);ok(/▢ пусто/.test(x)&&/\?/.test(x),'история: пусто и неизвестно');await p.locator('.grid button').nth(2).click();await tap(p,'Выпито');ok(await p.evaluate(()=>Object.keys(log).length>=3),'правка истории');await p.screenshot({path:OUT+'/history.png'});
  // проба, голос близкого
  await p.evaluate(()=>go('s_a'));await p.screenshot({path:OUT+'/alerts.png'});await tap(p,'Попробовать');const n0=await p.evaluate(()=>JSON.stringify(log));await p.click('#taken');ok(await scr(p)==='s_a'&&n0===await p.evaluate(()=>JSON.stringify(log)),'проба не меняет отметки');
  await tap(p,'Записать голос');await p.locator('#modal button').first().click();await p.waitForTimeout(400);await p.clock.runFor(500);await p.locator('#modal button').first().click();await p.waitForTimeout(500);await p.clock.runFor(100);ok(await p.evaluate(async()=>/^data:audio/.test(await DB.get('voice')||'')&&set.al.own===1),'голос близкого записан');
  await p.evaluate(()=>{go('event',{})});await tap(p,'Врач');await tap(p,'Один раз');await tap(p,'Сохранить');ok(await p.evaluate(()=>set.evs.length===2&&set.evs[1].date==='2026-12-31'),'дело на одну дату');await p.context().close();
  // вёрстка: все экраны, три языка, узкий экран, крупный текст
  const bad=[];await Promise.all(['uk','ru','en'].flatMap(l=>[[240,'m'],[240,'xl'],[360,'xl'],[390,'m']].map(async([w,txt])=>{const p=await open(D+'14:05:00'+TZ,{...SET,lang:l,txt,theme:w===360?'light':'dark',fill:{on:true,day:4,tm:'10:00'}},{rung:'2026-12-31|d|0',log:{'2026-12-31':{m:{s:'ok',at:+new Date(D+'08:15:00'+TZ)}}}},{width:w,height:700});
    for(const [s,a] of [['main'],['pills'],['rem',{k:'2026-12-31',id:'d'}],['done',{k:'2026-12-31',id:'m'}],['day'],['week'],['help'],['setup'],['set'],['s_p'],['slot',{id:'m'}],['s_a'],['s_e'],['event',{}],['s_k'],['s_m'],['s_h'],['s_v'],['s_i'],['ASK'],['LEFT']]){
      const r=await p.evaluate(([s,a])=>{if(s==='ASK'){snz={};log['2026-12-31']={e:{s:'ok',at:1}};set.rep=1;const m=sorted()[0];go('ask',{k:'2026-12-31',id:'m'})}else if(s==='LEFT'){setMark('2026-12-31','m','left');go('left',{k:'2026-12-31',id:'m'})}else go(s,a);
        const W=innerWidth,o=[];if(document.documentElement.scrollWidth>W||$('#main').scrollWidth>$('#main').clientWidth)o.push('scroll');document.querySelectorAll('header *,#main *,#bar *').forEach(e=>{if(e.closest('svg')||e.tagName==='OPTION'||e.hidden||e.id==='hold')return;const q=e.getBoundingClientRect();if(q.width&&(q.right>W+1||q.left<-1))o.push(e.tagName+':'+e.textContent.slice(0,20));if(e.tagName==='BUTTON'&&e.scrollWidth>e.clientWidth+2)o.push('btn:'+e.textContent.slice(0,24))});const w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);while(w.nextNode()){const n=w.currentNode;if(n.parentElement.offsetParent&&!/SCRIPT|STYLE/.test(n.parentElement.tagName)&&broken(n))o.push('слово: '+n.data.slice(0,30))}return[scr,o.slice(0,3)]},[s,a]);
      const want=s==='ASK'?'ask':s==='LEFT'?'left':s;if(r[0]!==want)bad.push(l+w+txt+' '+s+'→'+r[0]);if(r[1].length)bad.push(l+w+txt+' '+s+': '+r[1].join(' | '));
      if(w===240&&txt==='xl'&&l==='uk'||w===360&&l==='en')await p.screenshot({path:OUT+`/v-${l}${w}-${s}.png`})}
    await p.context().close()})));
  ok(!bad.length,'вёрстка 240–390, 3 языка, размер текста 1 и 1,3: '+bad.length+'\n  '+bad.slice(0,40).join('\n  '));
  ok(!errs.length,'нет ошибок JS '+[...new Set(errs)].join('; '));
  // состав файлов и версии
  const R=f=>fs.readFileSync(path.join(__dirname,'..',f),'utf8'),v=R('index.html').match(/APP_VERSION=(\d+)/)[1];ok(R('sw.js').includes("'myday-v"+v+"'")&&R('CHANGELOG.md').includes('## v'+v+'\n'),'версии совпадают: v'+v);
  const keys=(o,q='')=>Object.entries(o).flatMap(([k,x])=>x&&typeof x==='object'&&!Array.isArray(x)?keys(x,q+k+'.'):[q+k]);const TT=new Function(R('texts.js')+R('help.js')+';return [T,HELP]')();ok(['ru','en'].every(l=>keys(TT[0][l]).join()===keys(TT[0].uk).join()&&TT[1][l].length===TT[1].uk.length&&TT[1][l].every((a,i)=>a.length===TT[1].uk[i].length)),'тексты и справка есть на всех языках');
  await b.close();srv.close();console.log(fails?'ОШИБОК: '+fails:'Всё в порядке');process.exit(fails?1:0)
})().catch(e=>{console.error(e);process.exit(1)});
