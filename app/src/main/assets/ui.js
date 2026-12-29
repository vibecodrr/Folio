'use strict';
const $ = id => document.getElementById(id);
const paths = {
  search:'M20.5 20.5L16 16 M18 10.7a7.3 7.3 0 1 1-14.6 0 7.3 7.3 0 1 1 14.6 0',
  more:'M12 4v.5m0 7.25v.5m0 7.25v.5',
  phone:'M7 2h10q2 0 2 2v16q0 2-2 2H7q-2 0-2-2V4q0-2 2-2M10 18h4',
  plus:'M4.5 12h15M12 4.5v15',minus:'M4.5 12h15',x:'M6 6l12 12M6 18L18 6',
  image:'M5 3h14q2 0 2 2v14q0 2-2 2H5q-2 0-2-2V5q0-2 2-2M3 16l4-4 5 5 4-5 5 5M15 8a1 1 0 1 0 0 .1',
  video:'M5 5h9q2 0 2 2v10q0 2-2 2H5q-2 0-2-2V7q0-2 2-2M16 10l5-3v10l-5-3',
  audio:'M9 17.5V6l11-3v12M9 10l11-3M9 17.5a3 2.5 0 1 1-6 0 3 2.5 0 1 1 6 0M20 15a3 2.5 0 1 1-6 0 3 2.5 0 1 1 6 0',
  doc:'M6 2h8l5 5v13q0 2-2 2H6q-2 0-2-2V4q0-2 2-2M13 2v6h6M8 12h7m-7 4h5',
  folder:'M2.5 7q0-2 2-2H9l2.5 3h8q2 0 2 2v8q0 2-2 2h-15q-2 0-2-2zM3 10.5h18',
  back:'M20 12H4m7-7-7 7 7 7',arrow:'M4 12h16m-7-7 7 7-7 7',right:'M9 6l6 6-6 6',down:'M6 9l6 6 6-6',
  sort:'M3 6h12M3 12h9M3 18h5M18 11v9m-3-3 3 3 3-3', undo:'M4 10h10a6 6 0 1 1 0 12h-3M9 5l-5 5 5 5',
  bookmark:'M6 21V5q0-2 2-2h8q2 0 2 2v16l-6-4z',save:'M6 21V5q0-2 2-2h8q2 0 2 2v16l-6-4zM10 10h4m-2-2v4',
  settings:'M3 6h8m4 0h6M3 18h3m4 0h11M3 12h12m4 0h2M15 6a2 2 0 1 1-4 0 2 2 0 1 1 4 0M19 12a2 2 0 1 1-4 0 2 2 0 1 1 4 0M10 18a2 2 0 1 1-4 0 2 2 0 1 1 4 0',
  fit:'M4 9V4h5m6 0h5v5m0 6v5h-5m-6 0H4v-5M15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0',
  pin:'M12 22S4 15 4 10a8 8 0 1 1 16 0c0 5-8 12-8 12M15 10a3 3 0 1 1-6 0 3 3 0 1 1 6 0',
  route:'M8 6h9a3 3 0 0 1 0 6H7a3 3 0 0 0 0 6h9M8 6a2.5 2.5 0 1 1-5 0 2.5 2.5 0 1 1 5 0M21 18a2.5 2.5 0 1 1-5 0 2.5 2.5 0 1 1 5 0',
  trash:'M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7m4-7v7',
  speed:'M4 18a10 10 0 1 1 16 0M12 14l4-6M5 18h14', loop:'M4 11V9q0-3 3-3h13m-3-3 3 3-3 3M20 13v2q0 3-3 3H4m3-3-3 3 3 3',
  stop:'M6 6h12v12H6z', check:'M4 12l5 5 11-11', refresh:'M20 9a8 8 0 1 0 0 6M20 4v5h-5'
};
function icon(name) {
  const svg = document.createElementNS('http://www.w3.org/2000/svg','svg');
  const path = document.createElementNS(svg.namespaceURI,'path');
  path.setAttribute('d',paths[name]);
  Object.entries({viewBox:'0 0 24 24',width:22,height:22,fill:name==='stop'?'currentColor':'none',
    stroke:'currentColor','stroke-width':name==='more'?3.2:1.85,'stroke-linejoin':'round',
    'stroke-linecap':'round','aria-hidden':'true'}).forEach(([key,value])=>svg.setAttribute(key,value));
  svg.append(path);
  return svg;
}
document.querySelectorAll('[data-icon]').forEach(el=>el.append(icon(el.dataset.icon)));

function el(tag, text, className) {
  const node = document.createElement(tag);
  if (text) node.textContent = text;
  if (className) node.className = className;
  return node;
}
function button(label, style, action) {
  const node = el('button',label,style);
  node.onclick = action;
  return node;
}
function entry(title, info, symbol, color, action, remove) {
  const item = el('div','','item'), btn = button('','entry',action);
  const badge = el('i','',color), label = el('span',title);
  badge.append(icon(symbol));
  if (info) label.append(el('small',info));
  btn.append(badge,label);
  item.append(btn);
  if (remove) {
    const cross = button('','icon',remove);
    cross.setAttribute('aria-label','Remove ' + title);
    cross.append(icon('x'));
    item.append(cross);
  } else {
    const end = el('i');
    end.append(icon('right'));
    btn.append(end);
  }
  return item;
}
let toastTimer;
function toast(text) {
  clearTimeout(toastTimer);
  $('toast').textContent = text;
  $('toast').hidden = false;
  toastTimer = setTimeout(()=>$('toast').hidden=true,3500);
}
function sheet(title) {
  $('sheetTitle').textContent = title;
  $('content').textContent = '';
  $('overlay').hidden = false;
  return $('content');
}
function dismiss() {
  $('overlay').hidden = true;
  $('content').textContent = '';
}
$('dismiss').onclick = dismiss;
$('overlay').onclick = e=>{ if (e.target===$('overlay')) dismiss(); };

function units(n) {
  if (n < 0) return '';
  const u = ['B','kB','MB','GB','TB'];
  let i = 0;
  while (n >= 1000 && i < 4) { n /= 1000; i++; }
  return (i ? Number(n.toFixed(1)) : n) + ' ' + u[i];
}
let items = [], stack = [], sortBy = localStorage.getItem('sortBy') || 'name';
let showHidden = localStorage.getItem('hidden')==='true';
let appearance = localStorage.getItem('theme') || 'System';
const darkScheme = matchMedia('(prefers-color-scheme: dark)');
function applyTheme() {
  document.body.classList.toggle('dark',appearance==='Dark' || (appearance==='System' && darkScheme.matches));
}
darkScheme.addListener(applyTheme);
applyTheme();
function displayFile(item) {
  const kind = item.folder ? 'folder' : (item.type || '').split('/')[0];
  const color = {folder:'gold',image:'coral',audio:'mint',video:'violet'}[kind];
  const detail = item.folder ? (stack.length ? 'Folder' : 'Saved folder') :
      [units(item.size),item.time ? new Date(item.time).toLocaleDateString() : ''].filter(Boolean).join(' · ');
  return entry(item.name,detail,color ? kind : 'doc',color || 'blue',()=>{
    if (item.folder) {
      stack.push(item);
      browse();
    } else Folio.openFile(item.key);
  }, stack.length ? null : ()=>{
    const body = sheet('Remove shortcut?');
    body.append(el('p',item.name + ' will stay on the device. Folio will release access to this shortcut.'),
      button('Remove','primary',()=>{dismiss(); Folio.forget(item.key);}));
  });
}
function renderFiles() {
  const term = $('term').value.trim().toLowerCase();
  const home = !stack.length && !term;
  const visible = items.filter(item=>showHidden || !item.name.startsWith('.'));
  $('home').hidden = $('shelves').hidden = !home;
  $('path').hidden = !stack.length;
  $('results').hidden = home;
  if (home) {
    for (const folders of [true,false]) {
      const target = $(folders ? 'folders':'recent');
      target.textContent = '';
      visible.filter(f=>f.folder===folders).sort((a,b)=>b.time-a.time)
        .forEach(f=>target.append(displayFile(f)));
      if (!target.childElementCount) {
        target.append(folders ? entry('Browse a folder','Add a shortcut for quick access','folder','gold',()=>Folio.pick('folder')) :
          entry('Open a file','Files you select will appear here','doc','blue',()=>Folio.pick('*/*')));
      }
    }
  } else {
    if (stack.length) $('directory').textContent = stack[stack.length-1].name;
    const result = $('results');
    result.textContent = '';
    visible.filter(i=>i.name.toLowerCase().includes(term)).sort((a,b)=>
      Number(b.folder) - Number(a.folder) || (sortBy==='name' ? a.name.localeCompare(b.name) : b[sortBy]-a[sortBy]))
      .forEach(f=>result.append(displayFile(f)));
    if (!result.childElementCount) result.append(el('div',term?'No matching files or folders':'This folder is empty','empty'));
  }
}
function browse() {
  $('filter').hidden = true;
  $('term').value = '';
  $('browse').scrollTop = 0;
  items = [];
  renderFiles();
  if (stack.length) {
    $('results').textContent='';
    $('results').append(el('div','Loading…','empty'));
  }
  Folio.browse(stack.length ? stack[stack.length-1].key : '',showHidden);
}
function receive(event, raw) {
  if (event==='home') {
    const home = JSON.parse(raw);
    stack = [];
    const used = home.total - home.free, percent = Math.round(used * 100 / home.total);
    $('used').textContent = units(used);
    $('capacity').textContent = 'of ' + units(home.total);
    $('free').textContent = units(home.free) + ' free';
    $('percent').textContent = percent + '% used';
    $('meter').style.width = percent + '%';
    items = home.items;
    renderFiles();
  } else if (event==='children') {
    items = JSON.parse(raw);
    renderFiles();
  } else if (event==='access') {
    if (raw==='true' && enterStorage) openStorage();
    else {
      if (stack.length) { stack=[]; browse(); }
      toast(raw==='true' ? 'Device access enabled' : 'Using selected folders only');
    }
    enterStorage=false;
  } else if (event==='fileError') {
    if (stack.length) {stack.pop(); browse();}
    toast(raw);
  } else if (event==='message') toast(raw);
  else if (event==='places') places(JSON.parse(raw));
  else if (event==='startError') { starting = false; draw(); toast(raw); }
}
function goBack() {
  if (!$('overlay').hidden) dismiss();
  else if (!$('studio').hidden) leaveStudio();
  else if (!$('filter').hidden) $('cancelSearch').click();
  else if (stack.length) $('up').click();
  else return false;
  return true;
}
$('cancelSearch').onclick = ()=>{
  $('filter').hidden = true;
  $('term').value = '';
  renderFiles();
};
$('term').oninput = renderFiles;
$('search').onclick = ()=>{
  $('filter').hidden = false;
  $('term').placeholder = stack.length ? 'Search this folder' : 'Search saved items';
  $('browse').scrollTop = 0;
  $('term').focus();
};
$('up').onclick = ()=>{ stack.pop(); browse(); };
$('sort').onclick = ()=>{
  const body = sheet('Sort by');
  for (const [key,name] of Object.entries({name:'Name',time:'Recently modified',size:'Largest first'})) {
    body.append(entry(name,'',key===sortBy?'check':'sort','blue',()=>{
      sortBy=key; localStorage.setItem('sortBy',key); dismiss(); renderFiles();
    }));
  }
};
$('more').onclick = ()=>{
  const body = sheet('Files');
  for (const [label,symbol,action] of [
    ['Open file','doc',()=>Folio.pick('*/*')],['Add folder','folder',()=>Folio.pick('folder')],['Refresh','refresh',browse]
  ]) body.append(entry(label,'',symbol,'blue',()=>{dismiss(); action();}));
};
let enterStorage=false;
function openStorage() {
  stack=[{name:'Internal storage', key:'device'}];
  browse();
}
function storagePrompt(open) {
  const body=sheet('Browse device storage');
  body.append(el('p','Android can give Folio access to files in shared storage. Folio lists files on this device and opens the ones you choose. It does not upload, edit or delete them.'),
    el('p','You can revoke access in Android settings or use selected folders only.'),
    button('Review device access','primary',()=>{
      dismiss(); enterStorage=open; Folio.manageFiles();
    }),
    button('Choose one folder','secondary',()=>{dismiss(); Folio.pick('folder');}));
}
$('storage').onclick=()=>Folio.deviceAccess() ? openStorage() : storagePrompt(true);
$('storage').onkeydown=e=>{ if (e.key==='Enter' || e.key===' ') $('storage').click(); };
$('preferences').onclick=()=>{
  const body=sheet('Settings');
  const allowed=Folio.deviceAccess();
  body.append(
    entry('Device storage',allowed?'All files access · Manage':'Selected folders only','folder','gold',()=>{
      if (!allowed) return storagePrompt(false);
      dismiss(); enterStorage=false; Folio.manageFiles();
    }),
    entry('Appearance',appearance,'phone','violet',()=>{
      const list=sheet('Appearance');
      for (const option of ['System','Light','Dark']) list.append(entry(option,'',
        option===appearance?'check':'phone','violet',()=>{
          appearance=option; localStorage.setItem('theme',option); applyTheme(); $('preferences').click();
        }));
    }),
    entry('Show hidden files',showHidden?'On':'Off',showHidden?'check':'doc','mint',()=>{
      showHidden=!showHidden; localStorage.setItem('hidden',String(showHidden));
      if (stack.length) browse(); else renderFiles();
      $('preferences').click();
    }),
    entry('Sort folders by',{name:'Name',time:'Recently modified',size:'Largest first'}[sortBy],'sort','blue',()=>$('sort').click()),
    el('p','Folio 1.1.0','version'));
};
document.querySelectorAll('[data-pick]').forEach(b=>b.onclick=()=>{
  const type=b.dataset.pick;
  if (type==='folder' || type==='*/*' || !Folio.deviceAccess()) return Folio.pick(type);
  stack=[{name:b.textContent.trim(),key:'category:'+type}];
  browse();
});
let taps=[];
$('brand').onclick=()=>{
  const now=performance.now();
  taps=taps.filter(t=>now-t<1500);
  taps.push(now);
  if (taps.length===3) { taps=[]; enterStudio(); }
};
document.addEventListener('visibilitychange',()=>{taps=[];});
document.addEventListener('click',e=>{if (!$('brand').contains(e.target)) taps=[];},true);
browse();
