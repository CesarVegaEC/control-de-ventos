'use strict';
const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];
let token=sessionStorage.getItem('token')||'', user=null, pending=JSON.parse(sessionStorage.getItem('pending')||'null'), busy=false, historyNumber='',cursor=null;
let availabilityLoading=false,availabilityReady=false,availabilityRequest=0;
function selectedNumbers(){return $$('#available-bands input:checked').map(input=>input.value)}
function deliveryUI(){
 const blocked=!!pending||busy||availabilityLoading||!availabilityReady;
 $('#available-fieldset').disabled=blocked;
 $('#refresh-available').disabled=!!pending||busy||availabilityLoading;
 const count=selectedNumbers().length;
 $('#selection-count').textContent=count+' manilla'+(count===1?' seleccionada':'s seleccionadas');
 $('#assign-submit').disabled=blocked||count===0;
}
function notice(message,error=false){$('#notice').textContent=message;$('#notice').className=error?'error':'';$('#notice').hidden=false;clearTimeout(notice.timer);notice.timer=setTimeout(()=>$('#notice').hidden=true,11000)}
function safe(tag,text){const e=document.createElement(tag);e.textContent=text??'—';return e}
function pendingUI(){ $('#pending').hidden=!pending; $$('[data-mutation]').forEach(b=>b.disabled=!!pending||busy||b.dataset.self==="true"); $('#retry').disabled=busy;deliveryUI() }
async function api(route,data,key){
 const controller=new AbortController(), timeout=setTimeout(()=>controller.abort(),20000);
 try{
  const headers={};if(token)headers.Authorization='Bearer '+token;
  if(data!==undefined)headers['Content-Type']='application/json';if(key)headers['Idempotency-Key']=key;
  const r=await fetch('api/index.php?r='+encodeURIComponent(route),{method:data===undefined?'GET':'POST',headers,body:data===undefined?undefined:JSON.stringify(data),signal:controller.signal,cache:'no-store',redirect:'error'});
  let b;try{b=await r.json()}catch{throw Error('Respuesta no verificable. Sin confirmación del servidor')}
  if(!r.ok){const e=Error(b.message||'Solicitud rechazada');e.status=r.status;e.body=b;throw e}return b;
 }finally{clearTimeout(timeout)}
}
async function mutate(route,data){
 if(pending)throw Error('Primero resuelve la operación pendiente');
 pending={route,data,key:crypto.randomUUID(),owner:user.username};sessionStorage.setItem('pending',JSON.stringify(pending));pendingUI();return retry();
}
async function retry(){
 if(!pending||busy)return;
 if(!user||pending.owner!==user.username)throw Error('Inicia sesión con el usuario de la operación pendiente');
 busy=true;pendingUI();
 try{
  const p=pending;let b;
  try{b=await api(p.route,p.data,p.key)}catch(e){
   if(e.body?.operation_id===p.key){b=e.body}
   else if(e.status===422||e.status===400||e.status===415||e.status===413){pending=null;sessionStorage.removeItem('pending');throw e}
   else throw e;
  }
  if(b.operation_id!==p.key)throw Error('Sin confirmación del servidor');
  pending=null;sessionStorage.removeItem('pending');notice(b.message,!['ASSIGNED','IMPORTED','USER_CREATED','USER_UPDATED'].includes(b.code));
  if(b.code==='ASSIGNED')$('#assign-form').reset();
  if(b.code==='USER_CREATED')$('#user-form').reset();
  await refresh();return b;
 }catch(e){notice((pending?'Sin confirmación del servidor. ':'')+e.message,true);if(e.status===401)showLogin();throw e}
 finally{busy=false;pendingUI()}
}
function showLogin(){user=null;token='';sessionStorage.removeItem('token');$('#login').hidden=false;$('#workspace').hidden=true;$('#session').replaceChildren();++availabilityRequest;availabilityLoading=false;availabilityReady=false;$('#available-bands').replaceChildren();$('#assign-form').reset();$('#band').replaceChildren();$('#history').replaceChildren();$('#users-list').replaceChildren();pendingUI()}
async function start(){
 const me=await api('me');user=me.user;$('#login').hidden=true;$('#workspace').hidden=false;
 $('#session').replaceChildren(safe('span',user.display_name+' · '+(user.role==='admin'?'Administrador':'Operador')));
 const out=safe('button','Salir');out.className='secondary';out.onclick=async()=>{if(pending){notice('Resuelve primero la operación pendiente',true);return}try{await api('logout',{})}catch{}showLogin()};$('#session').append(out);
 const isAdmin=user.role==='admin';
 $('#operations').hidden=false;$('#operator-note').hidden=isAdmin;
 $$('[data-admin-only]').forEach(element=>element.hidden=!isAdmin);
 $$('[data-tab]').forEach(button=>button.classList.toggle('selected',button.dataset.tab==='delivery'));
 $$('[data-section]').forEach(section=>section.hidden=section.dataset.section!=='delivery');
 await refresh();pendingUI();
}
async function refresh(){
 if(!user)return;
 await loadAvailable();
 if(user.role!=='admin')return;
 const b=await api('stats');for(const k of ['total','assigned','inside'])$('#'+k).textContent=b.stats[k];
 if(!$('[data-section="users"]').hidden)await loadUsers();
}
async function loadAvailable(){
 const request=++availabilityRequest,selected=new Set(selectedNumbers());
 availabilityLoading=true;availabilityReady=false;deliveryUI();$('#availability-status').textContent='Consultando manillas sin asignar…';
 try{
  const b=await api('available-bands');
  if(request!==availabilityRequest)return;
  const options=b.numbers.map(number=>{
   const label=safe('label','');label.className='band-option';
   const input=document.createElement('input');input.type='checkbox';input.name='numbers';input.value=number;input.checked=selected.has(number);input.onchange=deliveryUI;
   label.append(input,safe('span',number));return label;
  });
  $('#available-bands').replaceChildren(...options);availabilityReady=true;
  $('#availability-status').textContent=options.length?'Disponibles para seleccionar: '+options.length:'No hay manillas sin asignar.';
 }catch(e){
  if(request!==availabilityRequest)return;
  $('#available-bands').replaceChildren();$('#availability-status').textContent='No se pudo consultar la disponibilidad. Actualiza la lista para reintentar.';throw e;
 }finally{if(request===availabilityRequest){availabilityLoading=false;deliveryUI()}}
}
$('#login-form').onsubmit=async e=>{
 e.preventDefault();const f=new FormData(e.target),button=e.submitter;button.disabled=true;
 try{
  if(pending&&f.get('username')!==pending.owner)throw Error('La operación pendiente pertenece a '+pending.owner);
  const b=await api('login',Object.fromEntries(f));token=b.token;sessionStorage.setItem('token',token);e.target.reset();await start();
 }catch(e){notice(e.message,true)}finally{button.disabled=false}
};
$$('[data-tab]').forEach(b=>b.onclick=()=>{if(!user||(b.dataset.tab!=='delivery'&&user.role!=='admin'))return;$$('[data-tab]').forEach(x=>x.classList.toggle('selected',x===b));$$('[data-section]').forEach(s=>s.hidden=s.dataset.section!==b.dataset.tab);if(b.dataset.tab==='users')loadUsers().catch(e=>notice(e.message,true));if(b.dataset.tab==='delivery')loadAvailable().catch(e=>notice(e.message,true))});
$('#assign-form').onsubmit=e=>{e.preventDefault();if(!availabilityReady||availabilityLoading||pending||busy)return;const f=new FormData(e.target),numbers=selectedNumbers();if(!numbers.length){notice('Selecciona al menos una manilla',true);return}mutate('assign',{identity:f.get('identity'),name:f.get('name'),numbers}).catch(()=>{})};
$('#refresh-available').onclick=()=>loadAvailable().catch(e=>notice(e.message,true));
$('#csv').onchange=async()=>{const f=$('#csv').files[0];$('#csv-info').textContent=f?f.name+' · '+f.size+' bytes. Se validará el lote completo.':'Selecciona un CSV'};
$('#import-form').onsubmit=async e=>{e.preventDefault();const f=$('#csv').files[0];if(!f||f.size>100000){notice('CSV requerido; máximo 100 KB',true);return}try{await mutate('import',{csv:await f.text()})}catch{}};
$('#user-form').onsubmit=e=>{e.preventDefault();mutate('users/create',Object.fromEntries(new FormData(e.target))).catch(()=>{})};
function table(headers,rows){
 const wrap=safe('div','');wrap.className='table-wrap';const t=document.createElement('table'),head=document.createElement('thead'),tr=document.createElement('tr');
 headers.forEach(h=>tr.append(safe('th',h)));head.append(tr);t.append(head);const body=document.createElement('tbody');
 rows.forEach(row=>{const tr=document.createElement('tr');row.forEach(v=>{const td=document.createElement('td');if(v instanceof Node)td.append(v);else td.textContent=v??'—';tr.append(td)});body.append(tr)});t.append(body);wrap.append(t);return wrap;
}
async function loadUsers(){
 const b=await api('users');$('#users-list').replaceChildren(table(['Usuario','Nombre','Perfil','Estado','Acción'],b.users.map(u=>{
 const btn=safe('button',+u.active?'Desactivar':'Activar');btn.className='secondary';btn.dataset.mutation='';btn.dataset.self=String(u.id)===String(user.id)?'true':'false';btn.disabled=!!pending||String(u.id)===String(user.id);
 btn.onclick=()=>mutate('users/status',{user_id:Number(u.id),active:!Number(u.active)}).catch(()=>{});
 return [u.username,u.display_name,u.role,+u.active?'Activo':'Inactivo',btn]
 })));pendingUI();
 // La propia cuenta no se puede desactivar.
 $$('#users-list button').forEach((btn,i)=>{if(String(b.users[i].id)===String(user.id))btn.disabled=true});
}
$('#search-form').onsubmit=async e=>{
 e.preventDefault();historyNumber=new FormData(e.target).get('number');cursor=null;
 try{
 const b=await apiQuery('band',{number:historyNumber});const w=b.band;
 const box=safe('div','');box.className='band-result';box.append(safe('strong','Manilla '+w.number),safe('div',(w.assigned==1?'Asignada':'Sin asignar')+' · '+(w.state==='inside'?'Dentro':'Fuera')));
 box.append(safe('div','Comprador: '+(w.buyer_name||'—')+' · '+(w.buyer_identity||'—')));
 if(w.entered_at)box.append(safe('div','Ingreso: '+w.entered_at+' UTC · '+w.entered_checkpoint));
 $('#band').replaceChildren(box);$('#history').replaceChildren();await loadHistory();
 }catch(e){$('#band').replaceChildren();$('#history').replaceChildren();$('#more-history').hidden=true;notice(e.message,true)}
};
async function apiQuery(route,params){
 // api() codifica el nombre de ruta; esta variante mantiene los parámetros separados.
 const c=new AbortController(),t=setTimeout(()=>c.abort(),20000);
 try{const q=new URLSearchParams({r:route,...params});const r=await fetch('api/index.php?'+q,{headers:{Authorization:'Bearer '+token},signal:c.signal,cache:'no-store',redirect:'error'});const b=await r.json();if(!r.ok)throw Error(b.message);return b}finally{clearTimeout(t)}
}
async function loadHistory(){
 const b=await apiQuery('history',{number:historyNumber,...(cursor?{before:cursor}:{})});
 $('#history').append(table(['Fecha UTC','Acción / resultado','Estados','Autorizó','Punto / motivo'],b.history.map(a=>[a.created_at,a.event+' / '+a.result,(a.previous_state||'—')+' → '+(a.next_state||'—'),a.actor,(a.checkpoint||'—')+(a.reason?' · '+a.reason:'')])));
 cursor=b.next_before;$('#more-history').hidden=!cursor;
}
$('#more-history').onclick=()=>loadHistory().catch(e=>notice(e.message,true));
$('#retry').onclick=()=>retry().catch(()=>{});$('#refresh').onclick=()=>refresh().then(()=>notice('Datos actualizados')).catch(e=>notice(e.message,true));
pendingUI();if(token)start().catch(e=>{showLogin();notice(e.message,true)});


