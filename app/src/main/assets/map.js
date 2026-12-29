'use strict';
let map, layers, live, timer, starting = false, active = false;
let points = [], speed = 5, loop = false, routeMode = false, undoStack = [];
let lastError = '', lastStatus = '', lastQuery;
const format = p => p.map(n=>n.toFixed(5)).join(', ');
const distance = m => m<1000 ? Math.round(m)+' m' : (m/1000).toFixed(2)+' km';
function timeLabel(m) {
  const seconds = Math.ceil(3.6*m/speed);
  if (seconds<60) return seconds+' sec';
  if (seconds<3600) return Math.ceil(seconds/60)+' min';
  return Math.floor(seconds/3600)+' h '+Math.floor(seconds/60)%60+' min';
}
function plan() { return {points,speed,loop:routeMode && loop,routeMode}; }
function read(key, fallback) {
  try { return JSON.parse(localStorage.getItem(key)) || fallback; }
  catch (_) { return fallback; }
}
function restore(obj) {
  points = obj.points;
  speed = obj.speed;
  loop = obj.loop;
  routeMode = obj.routeMode;
}
function remember() {
  undoStack.push(plan());
  if (undoStack.length>60) undoStack.shift();
}
function saveDraft() {
  localStorage.setItem('draft',JSON.stringify(plan()));
}
function initMap() {
  map = L.map('map',{zoomControl:false,worldCopyJump:true,doubleClickZoom:false,
    minZoom:2,maxZoom:19,maxBounds:[[-85.05,-540],[85.05,540]]});
  map.attributionControl.setPrefix(false);
  let loaded = 0;
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{
    maxZoom:19, attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
  }).on('loading',()=>{loaded=0;}).on('tileload',()=>{
    loaded++;
    $('offline').hidden=true;
  }).on('tileerror',()=>{ if (!loaded) $('offline').hidden=false; }).addTo(map);
  layers = L.layerGroup().addTo(map);
  map.on('click', e=>addPoint(e.latlng.wrap()));
  map.on('moveend',()=>{
    const c = map.getCenter().wrap();
    localStorage.setItem('view',JSON.stringify([c.lat,c.lng,map.getZoom()]));
  });
  const view = read('view',[51.5078,-0.1225,14]);
  map.setView([view[0],view[1]],view[2]);
  window.addEventListener('resize',()=>setTimeout(()=>map.invalidateSize(),100));
  if (window.ResizeObserver) new ResizeObserver(()=>map.invalidateSize()).observe($('canvas'));
}
function enterStudio() {
  $('files').hidden = true;
  $('studio').hidden = false;
  const current = Folio.currentPlan();
  if (!map) {
    restore(read('draft',plan()));
    initMap();
  }
  if (current) restore(JSON.parse(current));
  map.invalidateSize();
  active = !!current;
  lastStatus = '';
  lastError = JSON.parse(Folio.status()).error || '';
  draw();
  poll();
  if (current) fit();
  timer = setInterval(poll,500);
}
function leaveStudio() {
  if (starting) return toast('Waiting for Android…');
  clearInterval(timer);
  $('studio').hidden = true;
  $('files').hidden = false;
}
$('exit').onclick = leaveStudio;
$('zoomIn').onclick = ()=>map.zoomIn();
$('zoomOut').onclick = ()=>map.zoomOut();
function path() {
  const ordered = loop && routeMode && points.length>1 ? points.concat([points[0]]) : points;
  let previous;
  return ordered.map(([lat,lon])=>{
    if (previous!==undefined) lon+=360*Math.round((previous-lon)/360);
    previous=lon;
    return [lat,lon];
  });
}
function fit() {
  if (live && active) return map.setView(live.getLatLng(),Math.max(map.getZoom(),15));
  if (!points.length) return toast('Tap the map to place a point.');
  map.fitBounds(path(),{paddingTopLeft:[36,96],paddingBottomRight:[66,40],maxZoom:16});
}
$('fit').onclick = fit;
function addPoint(latlng) {
  if (active || starting) return;
  if (routeMode && points.length>=500) return toast('A route can have up to 500 points.');
  const p = [latlng.lat,latlng.lng];
  remember();
  points = routeMode ? points.concat([p]) : [p];
  draw();
}
function marker(p, i) {
  const options = routeMode ? {
    className:'point',html:String(i+1),iconSize:[32,32],iconAnchor:[16,16]
  } : {
    className:'pinMarker',iconSize:[42,52],iconAnchor:[21,50],
    html:'<svg width="42" height="52" viewBox="0 0 42 52"><path d="M21 50S2 31 2 21a19 19 0 1 1 38 0c0 10-19 29-19 29Z" fill="#5548df" stroke="white" stroke-width="3"/><circle cx="21" cy="21" r="7" fill="white"/></svg>'
  };
  const pin = L.marker(p,{icon:L.divIcon(options),draggable:!active&&!starting,
    title:'Point '+(i+1),autoPan:true}).addTo(layers);
  pin.on('dragend',()=>{
    if (active || starting) return;
    remember();
    const c = pin.getLatLng().wrap();
    points = points.map((v,j)=>i===j?[c.lat,c.lng]:v);
    draw();
  });
  pin.on('click',()=>{
    if (active || starting) return;
    const body = sheet(routeMode ? 'Point '+(i+1) : 'Pin');
    body.append(el('p',format(points[i])),
      button('Edit coordinates','secondary',()=>search(i)),
      button('Remove point','primary',()=>{remember(); points=points.filter((_,j)=>j!==i); dismiss(); draw();}));
  });
}
function draw() {
  saveDraft();
  layers.clearLayers();
  const line = path();
  let length = 0;
  for (let i=1;i<line.length;i++) length+=map.distance(line[i-1],line[i]);
  if (line.length>1) {
    L.polyline(line,{color:'white',weight:9,opacity:.9,interactive:false}).addTo(layers);
    L.polyline(line,{color:'#5145db',weight:5,interactive:false}).addTo(layers);
  }
  line.slice(0,points.length).forEach(marker);
  $('editor').hidden = $('find').hidden = active || starting;
  $('pin').classList.toggle('selected',!routeMode);
  $('route').classList.toggle('selected',routeMode);
  $('undo').disabled = !undoStack.length;
  $('save').disabled = $('clear').disabled = !points.length;
  $('options').hidden = !routeMode || active || starting;
  $('speed').querySelector('span').textContent = speed + ' km/h';
  $('loop').setAttribute('aria-pressed',String(loop));
  $('start').hidden = active;
  $('start').disabled = starting || (routeMode ? length<.5 : !points.length);
  $('start').textContent = starting ? 'Starting…' : routeMode ? 'Start route' : 'Set location';
  $('stop').hidden = !active;
  $('pause').hidden = $('progress').hidden = !active || !routeMode;
  $('library').disabled = active || starting;
  $('details').textContent = !routeMode ? (points.length ? format(points[0]) : 'Tap the map to drop a pin') :
    points.length<2 ? (points.length ? 'Add another point to start a route' : 'Tap the map to add route points') :
    points.length+' points  ·  '+distance(length)+'  ·  '+timeLabel(length);
  if (!active && live) {live.remove(); live=null;}
  map.invalidateSize();
}
function mode(value) {
  if (routeMode===value || active || starting) return;
  remember();
  routeMode=value;
  if (!value) points=points.slice(0,1);
  draw();
}
$('pin').onclick=()=>mode(false);
$('route').onclick=()=>mode(true);
$('clear').onclick=()=>{remember(); points=[]; draw();};
$('undo').onclick=()=>{if (undoStack.length) {restore(undoStack.pop()); draw();}};
$('loop').onclick=()=>{loop=!loop; draw();};
$('speed').onclick=()=>{
  const body=sheet('Travel speed');
  const presets=el('div','','row'), box=el('div','','inputbox'), input=el('input');
  input.type='number'; input.min=1; input.max=300; input.step=.1; input.value=speed;
  box.append(input,el('span','km/h'));
  for (const [name,kmh] of [['Walk',5],['Cycle',18],['Drive',50]]) {
    presets.append(button(name,'secondary',()=>input.value=kmh));
  }
  body.append(box,presets,button('Apply speed','primary',()=>{
    const n=Number(input.value);
    if (!(n>=1 && n<=300)) return toast('Choose a speed from 1 to 300 km/h.');
    speed=Math.round(n*10)/10; dismiss(); draw();
  }));
};
function setup(page) {
  const locationOff = page==='location', body=sheet(locationOff?'Turn on location':'Mock location setup');
  if (locationOff) body.append(el('p','Enable device location, then return to Folio and start again.'));
  else {
    body.append(el('p','In Developer options, open “Select mock location app” and choose Folio.'),
      el('p','If Developer options is hidden, go to Settings → About phone and tap Build number seven times.'),
      el('p','Android marks these locations as mock. Playback continues in the background until you stop it. A completed route holds its last point.'));
  }
  body.append(button(locationOff?'Location settings':'Developer options','primary',()=>{
    dismiss(); Folio.settings(page);
  }));
}
$('setup').onclick=()=>setup(Folio.readiness());
$('start').onclick=()=>{
  const check=Folio.readiness();
  if (check!=='ready') return setup(check);
  starting=true; lastError=''; lastStatus='';
  draw();
  Folio.start(JSON.stringify(plan()));
};
$('pause').onclick=()=>Folio.control(JSON.parse(Folio.status()).paused?'resume':'pause');
$('stop').onclick=()=>Folio.control('stop');
function poll() {
  const raw=Folio.status(), status=JSON.parse(raw);
  if (status.error && status.error!==lastError) {
    lastError=status.error;
    toast(lastError);
    starting=false;
    draw();
  }
  if (active!==!!status.active) {
    active=!!status.active;
    starting=false;
    lastStatus='';
    draw();
  }
  if (!active || lastStatus===raw) return;
  lastStatus=raw;
  const p=[status.lat,status.lon];
  const label = !routeMode?'Pin active':status.arrived?'Holding last point':status.paused?'Route paused':'Route active';
  $('details').textContent='';
  $('details').append(el('strong',label),el('small',format(p)+(routeMode?'  ·  '+(status.paused || status.arrived?0:speed)+' km/h':'')));
  $('progress').firstElementChild.style.width=(100*status.progress)+'%';
  $('pause').hidden = !routeMode || status.arrived;
  $('pause').textContent = status.paused?'Resume':'Pause';
  if (!live) live=L.marker(p,{icon:L.divIcon({className:'live',iconSize:[18,18]}),interactive:false,zIndexOffset:1000}).addTo(map);
  else live.setLatLng(p);
  map.invalidateSize();
}
function search(index) {
  const editing = Number.isInteger(index);
  const body=sheet(editing ? 'Edit coordinates' : 'Find a location');
  const box=el('div','','inputbox'), query=el('input'), found=el('div');
  query.placeholder='Place or latitude, longitude';
  query.type='search'; query.maxLength=160;
  if (editing) query.value=format(points[index]);
  box.append(icon('search'),query);
  const use=(lat,lon)=>{
    if (!Number.isFinite(lat) || !Number.isFinite(lon) || Math.abs(lat)>90 || Math.abs(lon)>180)
      return toast('Latitude must be within ±90 and longitude within ±180.');
    if (editing) {
      remember();
      points=points.map((p,i)=>i===index?[lat,lon]:p);
      draw();
    } else addPoint({lat,lng:lon});
    dismiss();
    map.setView([lat,lon],Math.max(map.getZoom(),15),{animate:false});
  };
  const submit=()=>{
    const text=query.value.trim();
    if (!text) return;
    const match=text.match(/^([+-]?\d+(?:\.\d+)?)(?:\s*,\s*|\s+)([+-]?\d+(?:\.\d+)?)$/);
    if (match) return use(Number(match[1]),Number(match[2]));
    found.textContent='Searching…';
    if (lastQuery && lastQuery.found===found && lastQuery.pending) return;
    lastQuery={found,use,pending:true};
    Folio.find(text);
  };
  query.onkeydown=e=>{if (e.key==='Enter') submit();};
  body.append(box,el('p','Enter a place or a coordinate pair, for example 51.5074, -0.1278.'),
    found,button('Search or set point','primary',submit));
  query.focus();
}
function places(results) {
  if (!lastQuery || !lastQuery.found.isConnected) return;
  const {found,use}=lastQuery;
  lastQuery.pending=false;
  found.textContent=results.length?'':'No results from the device search service. Try coordinates.';
  results.forEach(p=>found.append(entry(p.name || 'Location',format([p.lat,p.lon]),'pin','violet',()=>use(p.lat,p.lon))));
}
$('find').onclick=()=>search();
$('save').onclick=()=>{
  const body=sheet('Save '+(routeMode?'route':'pin')), box=el('div','','inputbox'), input=el('input');
  input.placeholder='Name'; input.maxLength=64;
  box.append(input);
  body.append(box,button('Save','primary',()=>{
    if (!input.value.trim()) return toast('Enter a name first.');
    const library=read('library',[]);
    library.unshift({name:input.value.trim(),data:plan()});
    try {localStorage.setItem('library',JSON.stringify(library));}
    catch (_) {return toast('Storage full. Remove a saved route and try again.');}
    dismiss();
    toast('Saved on this device');
  }));
  input.focus();
};
$('library').onclick=()=>{
  const library=read('library',[]), body=sheet('Saved locations');
  if (!library.length) body.append(el('p','Drop a pin or add route points, then tap the bookmark with a plus to save.'));
  library.forEach(({name,data},i)=>body.append(entry(name,
    data.routeMode ? data.points.length+' points · '+data.speed+' km/h' : format(data.points[0]),
    data.routeMode?'route':'pin','violet',()=>{
      remember(); restore(data); dismiss(); draw(); fit();
    },()=>{
      const confirm=sheet('Delete saved location?');
      confirm.append(el('p',name),button('Delete','danger',()=>{
        library.splice(i,1);
        localStorage.setItem('library',JSON.stringify(library));
        $('library').click();
      }));
    })));
};
