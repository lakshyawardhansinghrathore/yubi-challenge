'use strict';
const $ = id => document.getElementById(id);
const make = (tag, value, style) => {
  const node = document.createElement(tag);
  if (value !== undefined) node.textContent = value;
  if (style) node.className = style;
  return node;
};
const badge = verdict => make('span', verdict, 'badge ' + verdict);
const fmt = n => Number(n).toLocaleString(undefined,{maximumFractionDigits:2});
async function request(path, options) {
  const response = await fetch(path, options);
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    throw new Error(body.error || ('Request failed (' + response.status + ')'));
  }
  return response.json();
}
const api = path => request('/api/v1/' + path);
function table(headers, rows) {
  const wrap = make('div',undefined,'scroll'), grid = make('table'), head = grid.createTHead().insertRow();
  for (const label of headers) head.append(make('th',label));
  const body = grid.createTBody();
  for (const values of rows) {
    const row = body.insertRow();
    for (const v of values) {
      const cell = row.insertCell();
      if (v instanceof Node) cell.append(v); else cell.textContent = v;
    }
  }
  wrap.append(grid); return wrap;
}
function ledger(items) {
  if (!items.length) return make('p','No matching audits. Submit a transcript to create a record.','empty');
  return table(['Call ID','Agent','Verdict','Audited'],items.map(item => {
    const button = make('button',item.callId,'link');
    button.onclick = () => showDetail(item.callId).catch(failure);
    return [button,item.agentId,badge(item.verdict),new Date(item.auditedAt).toLocaleString()];
  }));
}
function line(name, value) {
  const row = make('div',undefined,'line');
  row.append(make('span',name),make('strong',fmt(value))); return row;
}
async function overview() {
  const [m,recent] = await Promise.all([api('metrics'),api('audits?size=5')]);
  const metrics = [['Audited calls',m.total],['Passed',m.counts.PASS],['For review',m.counts.REVIEW],['Failed',m.counts.FAIL],['Critical findings',m.critical]];
  $('cards').replaceChildren(...metrics.map(([label,value]) => {
    const c = make('div',undefined,'card'); c.append(make('span',label),make('strong',fmt(value))); return c;
  }));
  const bar = make('div',undefined,'stack');
  bar.setAttribute('aria-hidden','true');
  for (const [v,n] of Object.entries(m.counts)) {
    const piece = make('i',undefined,v); piece.style.width = (m.total ? 100*n/m.total : 0)+'%'; bar.append(piece);
  }
  $('distribution').replaceChildren(bar,...Object.entries(m.counts).map(([v,n])=>line(v,n)),
    make('p','Mean engine time · '+fmt(m.meanEngineMicros)+' µs'));
  $('categories').replaceChildren(...(m.categories.length ? m.categories.map(c=>line(c.label,c.total)) :
    [make('p','No policy findings recorded.','empty')]));
  $('recent').replaceChildren(ledger(recent.items));
}
let page = 0, searchVersion = 0;
async function list() {
  const version = ++searchVersion;
  const params = new URLSearchParams({page,size:10,q:$('query').value});
  if ($('verdict').value) params.set('verdict',$('verdict').value);
  const r = await api('audits?'+params);
  if (version!==searchVersion) return;
  $('ledger').replaceChildren(ledger(r.items)); $('prev').disabled = page===0;
  $('next').disabled = (page+1)*10>=r.total; $('page').textContent = r.total+' matches · page '+(page+1);
}
async function showDetail(id) {
  const r = await api('audits/'+encodeURIComponent(id));
  const rows = r.turns.map(t => {
    const findings = r.findings.filter(f=>f.turnIds.includes(t.turnId));
    const row = make('div',undefined,'turn'+(findings.length?' flag':''));
    row.append(make('b','Turn '+t.turnId+' · '+t.speaker),make('p',t.summary));
    for (const f of findings) row.append(make('p',f.policyId+' · '+f.evidence+' (turns '+f.turnIds.join(', ')+')'));
    return row;
  });
  $('evidence').replaceChildren(make('h3',id),badge(r.verdict),make('p',r.policyVersion+' · Redacted turn summaries'),...rows);
  $('detail').showModal();
}
async function policies() {
  const p = await api('policies'); $('revision').textContent = 'Revision '+p.version;
  $('catalog').replaceChildren(...p.items.map(rule=>{
    const row=make('div',undefined,'policy');
    row.append(make('span',rule.severity,'tag'),make('b',rule.id),make('p',rule.description)); return row;
  }));
}
async function benchmarks() {
  const b = await api('benchmarks');
  if (!b.runs.length) { $('runs').textContent='No benchmark results available.'; return; }
  $('environment').textContent = b.os+' · Java '+b.runtime+' · '+b.processors+' logical processors · synthetic workloads';
  $('runs').replaceChildren(table(['Scope','Calls','Workers','Trial','Calls/s','P95 ms','Errors'],b.runs.map(r=>
    [r.scope,fmt(r.calls),r.workers,r.trial,fmt(r.perSecond),fmt(r.p95Ms),r.errors])));
}
const views = {overview:['Audit overview',overview],audits:['Audit ledger',list],policies:['Policy catalog',policies],benchmarks:['Benchmarks',benchmarks]};
function failure(error) { $('notice').textContent = error.message; }
async function route() {
  const key = Object.hasOwn(views,location.hash.slice(1)) ? location.hash.slice(1) : 'overview';
  for(const name of Object.keys(views)) $(name).hidden=name!==key;
  for(const a of document.querySelectorAll('nav a')) {
    if(a.hash==='#'+key) a.setAttribute('aria-current','page'); else a.removeAttribute('aria-current');
  }
  $('notice').textContent=''; $('title').textContent=views[key][0]; await views[key][1]();
}
$('open-submit').onclick=()=>{$('submission-result').replaceChildren();$('submit').showModal();};
document.querySelectorAll('[data-close]').forEach(b=>b.onclick=()=>$(b.dataset.close).close());
let fileReadVersion=0;
$('file').onchange=async()=>{
  const version=++fileReadVersion;
  const f=$('file').files[0]; if(!f) return;
  $('input').value=''; $('sample').value=''; $('submission-result').replaceChildren();
  if(f.size>1048576){$('submission-result').textContent='Maximum upload is 1 MiB.';return;}
  try {
    const value=await f.text();
    if(version===fileReadVersion) $('input').value=value;
  } catch(e){if(version===fileReadVersion) $('submission-result').textContent=e.message;}
};
$('input').oninput=()=>{fileReadVersion++;};
$('send').onclick=async()=>{
  $('send').disabled=true;
  try {
    const body=JSON.parse($('input').value), batch=Array.isArray(body);
    const res=await request('/api/v1/audits'+(batch?'/batch':''),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
    const rows=batch?res.map(x=>[x.index+1,x.callId||'—',x.verdict||x.error,x.status]):[[1,res.callId,res.verdict,'Stored']];
    $('submission-result').replaceChildren(table(['Item','Call','Outcome','Status'],rows)); await route();
  } catch(e){$('submission-result').textContent=e.message;} finally{$('send').disabled=false;}
};
let timer;
$('query').oninput=()=>{page=0;clearTimeout(timer);timer=setTimeout(()=>list().catch(failure),150);};
$('verdict').onchange=()=>{page=0;list().catch(failure);};
$('prev').onclick=()=>{page--;list().catch(failure);}; $('next').onclick=()=>{page++;list().catch(failure);};
window.onhashchange=()=>route().catch(failure);
async function boot() {
  const [health,examples]=await Promise.all([api('health'),request('/examples.json')]);
  $('health').textContent=health.status==='UP'?'Engine online':'Unavailable'; $('signal').className='online';
  examples.forEach((e,i)=>$('sample').add(new Option(e.callId,i)));
  $('sample').onchange=()=>{fileReadVersion++;$('file').value='';if($('sample').value!=='') $('input').value=JSON.stringify(examples[$('sample').value],null,2);};
  await route();
}
boot().catch(failure);

