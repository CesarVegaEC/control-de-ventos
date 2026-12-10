import assert from 'node:assert/strict';
import {spawn,spawnSync} from 'node:child_process';
import {readFileSync,writeFileSync,existsSync} from 'node:fs';
import {resolve,dirname,join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {randomUUID} from 'node:crypto';
import http from 'node:http';
const root=resolve(dirname(fileURLToPath(import.meta.url)),'..');
const images=JSON.parse(readFileSync(join(root,'server/private/qr-originals/manifest.json'),'utf8')).images;
function movementData(route,data){if(route==='move-number'&&data&&data.image_sha256===undefined&&images[data.number])return {...data,image_sha256:images[data.number].sha256};return data;}
const php=process.env.PHP_BIN||'php';
const ext=process.env.PHP_EXT;
const args=ext?['-d','extension_dir='+ext,'-d','extension=pdo_mysql']:[];
const tests=[],servers=[];
function fixture(mode,...more){
 const r=spawnSync(php,[...args,join(root,'tests/fixture.php'),mode,...more],{encoding:'utf8',cwd:root});
 if(r.status!==0)throw Error(r.stderr||r.stdout);return r.stdout.trim();
}
function ok(name,work){return Promise.resolve().then(work).then(()=>{tests.push(name);console.log('PASS '+name)})}
const endpoint=port=>'http://127.0.0.1:'+port+'/api/index.php';
async function call(route,data,token,key=randomUUID(),port=8871,source='127.0.0.1'){
 data=movementData(route,data);
 const url=new URL(endpoint(port));url.searchParams.set('r',route.split('&')[0]);
 for(const [k,v] of new URLSearchParams(route.split('&').slice(1).join('&')))url.searchParams.set(k,v);
 const body=data===undefined?null:JSON.stringify(data),headers={};
 if(token)headers.Authorization='Bearer '+token;if(body!==null){headers['Content-Type']='application/json';headers['Content-Length']=Buffer.byteLength(body)}if(key)headers['Idempotency-Key']=key;
 return await new Promise((resolve,reject)=>{
  const req=http.request(url,{method:body===null?'GET':'POST',headers,localAddress:source},res=>{
   let raw='';res.on('data',c=>raw+=c);res.on('end',()=>{try{resolve({status:res.statusCode,body:JSON.parse(raw)})}catch{reject(Error(raw))}});
  });req.setTimeout(10000,()=>req.destroy(Error('timeout')));req.on('error',reject);if(body!==null)req.write(body);req.end();
 });
}
async function loseResponse(route,data,token,key){
 data=movementData(route,data);
 const url=endpoint(8871)+'?r='+route,body=JSON.stringify(data);
 await new Promise((resolve,reject)=>{
  const req=http.request(url,{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json','Content-Length':Buffer.byteLength(body),'Idempotency-Key':key}},res=>{
   // Se corta el socket antes de leer el cuerpo confirmado por el servidor.
   res.destroy();req.destroy();resolve();
  });req.once('error',reject);req.write(body);req.end();
 });
}
async function start(port){
 const child=spawn(php,[...args,'-S','127.0.0.1:'+port,'-t',join(root,'server/public'),join(root,'tests/fixture-router.php')],{cwd:root,env:{...process.env,MANILLAS_CONFIG:join(root,'tests/runtime/config.php')},stdio:['ignore','ignore','pipe']});servers.push(child);
 await new Promise((resolve,reject)=>{const t=setTimeout(()=>reject(Error('PHP start timeout')),5000);child.stderr.on('data',c=>{if(c.toString().includes('started')){clearTimeout(t);resolve()}});child.on('exit',code=>reject(Error('PHP exit '+code)))});
}
async function parallel(a,b,number){
 const lock=spawn(php,[...args,join(root,'tests/fixture.php'),'lock',number],{cwd:root,stdio:['ignore','pipe','pipe']});
 await new Promise((resolve,reject)=>{lock.stdout.once('data',resolve);lock.on('error',reject)});
 const results=await Promise.all([a(),b()]);await new Promise(resolve=>lock.exitCode!==null?resolve():lock.once('exit',resolve));return results;
}
let metadata,admin,op1,op2;
try{
 metadata=JSON.parse(fixture('setup'));console.log(metadata);await start(8871);await start(8872);
 const login=async u=>{const r=await call('login',{username:u,password:'Test-password-2026!'});assert.equal(r.status,200);return r.body.token};
 await ok('Inicio de sesión individual y credenciales incorrectas',async()=>{
  assert.equal((await call('login',{username:'op1',password:'incorrecta'})).status,401);
  admin=await login('admin');op1=await login('op1');op2=await login('op2');
  assert.notEqual(op1,op2);assert.equal((await call('me',undefined)).status,401);
 });
 await ok('Bloqueo por IP de origen no autorizada en login y consulta',async()=>{
  assert.equal((await call('login',{username:'admin',password:'Test-password-2026!'},null,randomUUID(),8871,'127.0.0.2')).body.code,'IP_DENIED');
  assert.equal((await call('me',undefined,admin,randomUUID(),8871,'127.0.0.2')).status,403);
  assert.equal(fixture('gate'),'4');
 });
 const csv=readFileSync(join(root,'examples/manillas-originales.csv'),'utf8');
 await ok('Importación inválida no guarda filas; valida la última fila',async()=>{
  const invalid=csv.trimEnd().split(/\r?\n/);invalid[1000]='01000,hie98J';
  assert.equal((await call('import',{csv:invalid.join('\n')},admin)).status,422);
  assert.equal(JSON.parse(fixture('audit')).count,0);
  assert.equal((await call('import',{csv:csv.replace('00001,hie98J','1,hie98J')},admin)).status,422);
  assert.equal((await call('import',{csv:csv.replace('00001,hie98J','00001,ABCDEFG')},admin)).status,422);
 });
 await ok('Lote de 1000, ceros iniciales y QR distintos por mayúsculas',async()=>{
  assert.equal((await call('import',{csv},admin)).body.count,1000);
  assert.equal(fixture('image-check-case','00001'),'OK');
  assert.equal(JSON.parse(fixture('audit')).count,1000);
  assert.equal((await call('import',{csv},admin)).body.code,'ALREADY_IMPORTED');
  assert.equal((await call('band&number=00001',undefined,admin)).body.band.number,'00001');
 });
 await ok('Disponibilidad inicial: 15 números desde la base, orden ascendente y ceros conservados',async()=>{
  const r=await call('available-bands',undefined,admin);
  assert.equal(r.status,200);
  assert.deepEqual(r.body.numbers,Array.from({length:15},(_,i)=>String(i+1).padStart(5,'0')));
  assert.ok(r.body.numbers.every(n=>typeof n==='string'));
  assert.equal((await call('available-bands',undefined)).status,401);
  assert.equal((await call('available-bands',undefined,admin,randomUUID(),8871,'127.0.0.2')).status,403);
 });
 await ok('Permisos API: operador puede consultar disponibilidad y no accede a administración',async()=>{
  assert.deepEqual((await call('available-bands',undefined,op1)).body.numbers,(await call('available-bands',undefined,admin)).body.numbers);
  assert.equal((await call('assign',{},undefined)).status,401);
  assert.equal((await call('assign',{},op1,randomUUID(),8871,'127.0.0.2')).status,403);
  for(const route of ['import','unlock','users/create','users/status'])assert.equal((await call(route,{},op1)).status,403,route);
  for(const route of ['band&number=00001','history&number=00001','users','stats'])assert.equal((await call(route,undefined,op1)).status,403,route);
 });
 await ok('Entrega múltiple por operador: auditoría individual, reintento y rechazo de doble asignación',async()=>{
  const data={identity:'0012345678',name:'Comprador prueba',numbers:['00001','00002','00003','00004','00005','00006','00007','00008']},key=randomUUID();
  const assigned=await call('assign',data,op1,key);assert.equal(assigned.body.code,'ASSIGNED');
  assert.deepEqual(await call('assign',data,op1,key),assigned);
  const audit=JSON.parse(fixture('audit')).audit.filter(row=>row.operation_id===key);
  assert.equal(audit.length,8);assert.ok(audit.every(row=>row.actor==='op1'&&row.event==='assign'));
  assert.equal((await call('assign',data,op2,key)).body.code,'IDEMPOTENCY_CONFLICT');
  assert.equal((await call('assign',{identity:'0012345678',name:'Comprador prueba',numbers:['00009','00001']},op1)).body.code,'ALREADY_ASSIGNED');
  assert.equal((await call('band&number=00009',undefined,admin)).body.band.assigned,0);
  assert.equal((await call('assign',{identity:'0012345678',name:'Comprador prueba',numbers:['00009','99999']},admin)).body.code,'UNKNOWN_NUMBER');
  assert.equal((await call('band&number=00009',undefined,admin)).body.band.assigned,0);
  assert.equal((await call('band&number=00001',undefined,admin)).body.band.buyer_identity,'••••5678');
 });
 await ok('Disponibilidad tras entrega: excluye asignadas y completa los siguientes 15 números',async()=>{
  const r=await call('available-bands',undefined,admin);
  assert.equal(r.status,200);
  assert.deepEqual(r.body.numbers,Array.from({length:15},(_,i)=>String(i+9).padStart(5,'0')));
 });
async function binary(path,token,source='127.0.0.1'){
 return await new Promise((resolve,reject)=>{
  const req=http.request('http://127.0.0.1:8871'+path,{headers:token?{Authorization:'Bearer '+token}:{},localAddress:source},res=>{
   const chunks=[];res.on('data',c=>chunks.push(c));res.on('end',()=>{
    const bytes=Buffer.concat(chunks);let body=null;
    if((res.headers['content-type']||'').includes('application/json'))body=JSON.parse(bytes.toString('utf8'));
    resolve({status:res.statusCode,headers:res.headers,bytes,body});
   });
  });req.on('error',reject);req.end();
 });
}
 await ok('PNG original 00003: respuesta byte a byte, proporciones, márgenes y consulta sin movimientos',async()=>{
  const before=JSON.parse(fixture('audit'));
  const preview=await call('validation-band&number=00003',undefined,op1);
  assert.equal(preview.body.band.qr,'7D4AhZ');assert.equal(preview.body.band.original_image.available,true);
  const response=await binary('/api/index.php?r=qr-image&number=00003',op1);
  assert.equal(response.status,200);assert.equal(response.headers['content-type'],'image/png');
  assert.deepEqual(response.bytes,readFileSync(join(root,'server/private/qr-originals/00003.png')));
  assert.equal(response.headers['x-original-qr-sha256'],'0961498e9480fb686a18c56636655aadffbc67ca8252fa270f7366df29bce17d');
  assert.equal(preview.body.band.original_image.width,580);assert.equal(preview.body.band.original_image.height,580);
  assert.ok(response.headers['cache-control'].includes('no-store'));
  const after=JSON.parse(fixture('audit'));assert.equal(after.audit.length,before.audit.length);assert.equal(after.operations,before.operations);
  writeFileSync(join(root,'tests/runtime/api-00003.png'),response.bytes);
 });
 await ok('Imágenes: sesión obligatoria, roles permitidos, token por URL ignorado e IP no autorizada rechazada',async()=>{
  const url='/api/index.php?r=qr-image&number=00003';
  assert.equal((await binary(url,undefined)).status,401);
  assert.equal((await binary(url+'&token='+op1,undefined)).status,401);
  assert.equal((await binary(url,op1,'127.0.0.2')).status,403);
  assert.equal((await binary(url,admin)).status,200);
 });
 await ok('Imágenes: cinco dígitos exactos, sin rutas del cliente y carpeta privada no publicada',async()=>{
  for(const n of ['3','00003.png','..%2Fconfig.php','%2Fetc%2Fpasswd'])assert.equal((await binary('/api/index.php?r=qr-image&number='+n,op1)).status,422);
  assert.equal((await binary('/api/index.php?r=qr-image&number=99999',op1)).body.code,'UNKNOWN_NUMBER');
  const withPath=await binary('/api/index.php?r=qr-image&number=00003&file=../../config.php&path=/etc/passwd',op1);
  assert.deepEqual(withPath.bytes,readFileSync(join(root,'server/private/qr-originals/00003.png')));
  const direct=await binary('/private/qr-originals/00003.png',undefined);
  assert.ok(!(direct.headers['content-type']||'').includes('image/png'));
  assert.notDeepEqual(direct.bytes,readFileSync(join(root,'server/private/qr-originals/00003.png')));
 });
 await ok('Imagen ausente: mensaje exacto y validación manual rechazada sin cambiar estado',async()=>{
  fixture('image-hide','00007');
  try{
   const preview=await call('validation-band&number=00007',undefined,op1);assert.equal(preview.body.band.original_image.available,false);
   const response=await binary('/api/index.php?r=qr-image&number=00007',op1);assert.equal(response.status,404);assert.equal(response.body.message,'Imagen original del QR no disponible');
   const movement=await call('move-number',{number:'00007',checkpoint_id:1,mode:'entry'},op1);
   assert.equal(movement.body.code,'ORIGINAL_IMAGE_UNAVAILABLE');assert.equal(movement.body.approved,false);
   assert.equal((await call('band&number=00007',undefined,admin)).body.band.state,'outside');
  }finally{fixture('image-restore','00007')}
 });
 await ok('PNG alterado y QR diferente en mayúsculas frente a la base son rechazados',async()=>{
  try{
   fixture('image-corrupt','00007');
   assert.equal((await binary('/api/index.php?r=qr-image&number=00007',op1)).body.code,'ORIGINAL_IMAGE_UNAVAILABLE');
   fixture('image-restore','00007');fixture('image-db-mismatch','00007');
   const response=await call('validation-band&number=00007',undefined,op1);assert.equal(response.body.band.original_image.available,false);
   assert.equal((await binary('/api/index.php?r=qr-image&number=00007',op1)).status,404);
  }finally{fixture('image-restore','00007')}
 });
 await ok('Movimiento por número exige huella de imagen y mantiene reintento original aun si luego falta el PNG',async()=>{
  const body={number:'00007',checkpoint_id:1,mode:'entry'};
  for(const proof of ['',null,'0'.repeat(64)]){
   const response=await call('move-number',{...body,image_sha256:proof},op1);
   assert.equal(response.body.code,'ORIGINAL_IMAGE_UNAVAILABLE');assert.equal(response.body.approved,false);
  }
  const key=randomUUID(),first=await call('move-number',body,op1,key);assert.equal(first.body.code,'ENTRY_OK');
  fixture('image-hide','00007');
  try{assert.deepEqual(await call('move-number',body,op1,key),first);assert.equal(JSON.parse(fixture('audit')).audit.filter(a=>a.operation_id===key).length,1);}
  finally{fixture('image-restore','00007')}
  assert.equal((await call('move-number',{...body,mode:'exit'},op1)).body.code,'EXIT_OK');
 });
 await ok('Los 1000 PNG y sus QR coinciden con la base mediante el verificador privado de hosting',async()=>{
  const r=spawnSync(php,[...args,join(root,'server/bin/verify-original-images.php')],{cwd:root,encoding:'utf8',env:{...process.env,MANILLAS_CONFIG:join(root,'tests/runtime/config.php')}});
  assert.equal(r.status,0,r.stdout+r.stderr);assert.ok(r.stdout.includes('1000 imágenes privadas coinciden'));
 });

 const move=(qr,mode='entry',key=randomUUID(),port=8871,token=op1)=>call('move',{qr,mode,checkpoint_id:1},token,key,port);
 await ok('QR desconocido, no asignada y distinción exacta de mayúsculas',async()=>{
  assert.equal((await move('XYZ999')).body.code,'UNKNOWN_QR');
  assert.equal((await move('HIE98J')).body.code,'UNKNOWN_QR');
  assert.equal((await move('OshQ7h')).body.code,'UNASSIGNED');
  assert.equal((await move('rIc348')).body.code,'ENTRY_OK');
  assert.equal((await move('hie98J')).body.code,'ENTRY_OK');
 });
 await ok('Reingreso rechazado con hora y punto; salida repetida devuelve Fuera',async()=>{
  const r=await move('hie98J');assert.equal(r.body.code,'ALREADY_INSIDE');assert.equal(r.body.approved,false);assert.ok(r.body.entered_at);assert.equal(r.body.entered_checkpoint,'Acceso principal');
  assert.equal((await move('hie98J','exit')).body.code,'EXIT_OK');
  assert.equal((await move('hie98J','exit')).body.code,'ALREADY_OUTSIDE');
 });
 await ok('Tres ciclos completos de entrada y salida',async()=>{
  for(let i=0;i<3;i++){assert.equal((await move('hie98J')).body.code,'ENTRY_OK');assert.equal((await move('hie98J','exit')).body.code,'EXIT_OK')}
 });
 await ok('Dos conexiones simultáneas: exactamente un ingreso aprobado',async()=>{
  const r=await parallel(()=>move('7D4AhZ','entry',randomUUID(),8871),()=>move('7D4AhZ','entry',randomUUID(),8872,op2),'00003');
  assert.deepEqual(r.map(x=>x.body.code).sort(),['ALREADY_INSIDE','ENTRY_OK']);
 });
 await ok('Pérdida de respuesta: reintento devuelve resultado idéntico y una auditoría',async()=>{
  const key=randomUUID();await loseResponse('move',{qr:'yS2zz5',mode:'entry',checkpoint_id:1},op1,key);
  const first=await move('yS2zz5','entry',key);
  // Tras el corte de socket, se reenvía el UUID original.
  const replay=await move('yS2zz5','entry',key,8872);
  assert.deepEqual(replay,first);assert.equal(first.body.code,'ENTRY_OK');
  const reordered=await call('move',{mode:'entry',checkpoint_id:1,qr:'yS2zz5'},op1,key);assert.deepEqual(reordered,first);
  assert.equal(JSON.parse(fixture('audit')).audit.filter(a=>a.operation_id===key).length,1);
  assert.equal((await move('yS2zz5','exit',key)).body.code,'IDEMPOTENCY_CONFLICT');
  assert.equal((await move('yS2zz5','entry',key,8872,op2)).body.code,'IDEMPOTENCY_CONFLICT');
 });
 await ok('Reintentos simultáneos con mismo UUID producen un solo movimiento',async()=>{
  const key=randomUUID();const r=await parallel(()=>move('5iy5rF','entry',key,8871),()=>move('5iy5rF','entry',key,8872),'00005');
  assert.deepEqual(r[0],r[1]);assert.equal(JSON.parse(fixture('audit')).audit.filter(a=>a.operation_id===key).length,1);
 });
 await ok('Fallo de auditoría revierte estado y operación; reintento posterior seguro',async()=>{
  fixture('fail-audit');const key=randomUUID();
  try{
   assert.equal((await move('nY5ntu','entry',key)).status,503);
   assert.equal((await call('band&number=00006',undefined,admin)).body.band.state,'outside');
   assert.equal(JSON.parse(fixture('audit')).audit.filter(a=>a.operation_id===key).length,0);
  }finally{fixture('restore-audit')}
  assert.equal((await move('nY5ntu','entry',key)).body.code,'ENTRY_OK');
 });
 await ok('Desbloqueo: cédula incorrecta, motivo vacío, cédula correcta y reingreso',async()=>{
  const body={number:'00003',identity:'9999999999',reason:'Validación presencial del comprador',checkpoint_id:2};
  assert.equal((await call('unlock',body,admin)).body.code,'IDENTITY_MISMATCH');
  assert.equal((await call('band&number=00003',undefined,admin)).body.band.state,'inside');
  assert.equal((await call('unlock',{...body,identity:'0012345678',reason:' '},admin)).status,422);
  assert.equal((await call('unlock',{...body,identity:'0012345678'},admin)).body.code,'UNLOCK_OK');
  assert.equal((await move('7D4AhZ')).body.code,'ENTRY_OK');
 });
 await ok('Historial conserva actor, hora, punto, motivo y estados; no expone cédula',async()=>{
  const rows=(await call('history&number=00003',undefined,admin)).body.history;
  const unlocked=rows.find(a=>a.result==='UNLOCK_OK');
  assert.equal(unlocked.actor,'admin');assert.equal(unlocked.checkpoint,'Acceso secundario');assert.ok(unlocked.created_at);
  assert.equal(unlocked.reason,'Validación presencial del comprador');assert.equal(unlocked.previous_state,'inside');assert.equal(unlocked.next_state,'outside');
  assert.ok(rows.find(a=>a.result==='IDENTITY_MISMATCH'));
  assert.ok(!JSON.stringify(rows).includes('0012345678'));
 });
 await ok('Validación por número: consulta original de QR y datos enmascarados sin modificar estado ni auditoría',async()=>{
  const before=JSON.parse(fixture('audit'));
  const r=await call('validation-band&number=00001',undefined,op1);
  assert.equal(r.status,200);assert.equal(r.body.band.number,'00001');assert.equal(r.body.band.qr,'hie98J');
  assert.equal(r.body.band.buyer_name,'Comprador prueba');assert.equal(r.body.band.buyer_identity,'••••5678');
  assert.equal((await call('validation-band&number=00002',undefined,op1)).body.band.qr,'rIc348');
  assert.equal((await call('validation-band&number=00001',undefined,admin)).status,200);
  assert.equal((await call('validation-band&number=00001',undefined)).status,401);
  const after=JSON.parse(fixture('audit'));assert.equal(after.audit.length,before.audit.length);assert.equal(after.operations,before.operations);
  assert.equal(r.body.band.state,'outside');assert.ok(!JSON.stringify(r.body).includes('0012345678'));
 });
 await ok('Validación por número: inexistente, formato de cinco dígitos y manilla sin asignar',async()=>{
  assert.equal((await call('validation-band&number=99999',undefined,op1)).body.code,'UNKNOWN_NUMBER');
  assert.equal((await call('validation-band&number=1',undefined,op1)).status,422);
  assert.equal((await call('move-number',{number:1,checkpoint_id:1,mode:'entry'},op1)).status,422);
  const unknown=await call('move-number',{number:'99999',checkpoint_id:1,mode:'entry'},op1);
  assert.equal(unknown.body.code,'UNKNOWN_NUMBER');assert.equal(unknown.body.approved,false);assert.deepEqual(unknown.body.history,[]);assert.equal(unknown.body.band,null);
  const unassigned=await call('validation-band&number=00009',undefined,op1);
  assert.equal(unassigned.body.band.qr,'OshQ7h');assert.equal(unassigned.body.band.assigned,0);
  assert.equal((await call('move-number',{number:'00009',checkpoint_id:1,mode:'entry'},op1)).body.code,'UNASSIGNED');
 });
 await ok('Validación manual aplica los mismos ciclos y rechazo de reingreso; auditoría identifica el origen',async()=>{
  const body={number:'00007',checkpoint_id:2,mode:'entry'},key=randomUUID();
  const first=await call('move-number',body,op1,key);
  assert.equal(first.body.code,'ENTRY_OK');assert.equal(first.body.source,'number');assert.equal(first.body.band.number,'00007');
  const again=await call('move-number',body,op1);assert.equal(again.body.code,'ALREADY_INSIDE');assert.equal(again.body.entered_checkpoint,'Acceso secundario');assert.ok(again.body.entered_at);
  assert.ok(again.body.history.length>0);
  for(const row of again.body.history){assert.deepEqual(Object.keys(row).sort(),['operator','point_reason','time']);assert.match(row.time,/^\d{2}:\d{2}:\d{2}$/)}
  assert.equal((await call('move-number',{...body,mode:'exit'},op1)).body.code,'EXIT_OK');
  assert.equal((await call('move-number',{...body,mode:'exit'},op1)).body.code,'ALREADY_OUTSIDE');
  for(let i=0;i<2;i++){assert.equal((await call('move-number',body,op1)).body.code,'ENTRY_OK');assert.equal((await call('move-number',{...body,mode:'exit'},op1)).body.code,'EXIT_OK')}
  const a=JSON.parse(fixture('audit')).audit.find(a=>a.operation_id===key);
  assert.equal(a.reason,'Validación por número');assert.equal(a.event,'entry_number');assert.equal(a.actor,'op1');assert.equal(a.point,'Acceso secundario');assert.equal(a.previous_state,'outside');assert.equal(a.next_state,'inside');assert.ok(a.created_at);
 });
 await ok('Validación manual no concede desbloqueo ni privilegios administrativos al operador',async()=>{
  const r=await call('move-number',{number:'00002',checkpoint_id:1,mode:'entry',force:true},op1);
  assert.equal(r.body.code,'ALREADY_INSIDE');assert.equal((await call('validation-band&number=00002',undefined,op1)).body.band.state,'inside');
  assert.equal((await call('unlock',{number:'00002',identity:'0012345678',reason:'No permitido',checkpoint_id:1},op1)).status,403);
  assert.equal((await call('history&number=00002',undefined,op1)).status,403);
  assert.equal((await call('validation-history&number=00002',undefined,op1)).status,200);
  assert.equal((await call('validation-history&number=00002&before=0',undefined,op1)).status,422);
  assert.equal((await call('validation-history&number=99999',undefined,op1)).status,404);
 });
 await ok('Concurrencia entre escaneo y validación manual: solo un ingreso aprobado',async()=>{
  const body={number:'00007',checkpoint_id:1,mode:'entry'};
  const r=await parallel(()=>call('move-number',body,op1,randomUUID(),8871),()=>move('TLMSe4','entry',randomUUID(),8872,op2),'00007');
  assert.deepEqual(r.map(x=>x.body.code).sort(),['ALREADY_INSIDE','ENTRY_OK']);
 });
 await ok('Manual simultáneo y pérdida de respuesta conservan UUID, resultado original y una sola auditoría',async()=>{
  const body={number:'00008',checkpoint_id:1,mode:'entry'},key=randomUUID();
  const results=await parallel(()=>call('move-number',body,op2,key,8871),()=>call('move-number',body,op2,key,8872),'00008');
  assert.deepEqual(results[0],results[1]);assert.equal(results[0].body.code,'ENTRY_OK');
  assert.equal(JSON.parse(fixture('audit')).audit.filter(a=>a.operation_id===key).length,1);
  const exit={...body,mode:'exit'},lost=randomUUID();await loseResponse('move-number',exit,op2,lost);
  const retry=await call('move-number',exit,op2,lost);assert.equal(retry.body.code,'EXIT_OK');assert.deepEqual(await call('move-number',exit,op2,lost),retry);
  assert.equal(JSON.parse(fixture('audit')).audit.filter(a=>a.operation_id===lost).length,1);
  assert.equal((await call('move',{qr:'bIjkk0',checkpoint_id:1,mode:'exit'},op2,lost)).body.code,'IDEMPOTENCY_CONFLICT');
 });
 await ok('Manual: rollback si falla auditoría y reintento seguro con la misma operación',async()=>{
  const body={number:'00008',checkpoint_id:1,mode:'entry'},key=randomUUID();
  fixture('fail-audit');
  try{assert.equal((await call('move-number',body,op2,key)).status,503);assert.equal((await call('validation-band&number=00008',undefined,op2)).body.band.state,'outside')}
  finally{fixture('restore-audit')}
  assert.equal((await call('move-number',body,op2,key)).body.code,'ENTRY_OK');
 });
 await ok('Historial limitado pagina y oculta cédulas en motivos sin devolver campos administrativos',async()=>{
  for(let i=0;i<51;i++)await call('move-number',{number:'00008',checkpoint_id:1,mode:'entry'},op2);
  const first=await call('validation-history&number=00008',undefined,op2);
  assert.equal(first.body.history.length,50);assert.ok(first.body.next_before);
  const second=await call('validation-history&number=00008&before='+first.body.next_before,undefined,op2);assert.ok(second.body.history.length>0);
  await call('unlock',{number:'00008',identity:'0012345678',reason:'Comprobación documento 0012345678',checkpoint_id:1},admin);
  const limited=await call('validation-history&number=00008',undefined,op2);
  assert.ok(limited.body.history.some(a=>a.point_reason.includes('documento ••••5678')));
  assert.ok(!JSON.stringify(limited.body).includes('0012345678'));assert.ok(!JSON.stringify(limited.body).includes(op2));
  for(const row of limited.body.history)assert.deepEqual(Object.keys(row).sort(),['operator','point_reason','time']);
 });

 await ok('Asignación simultánea por dos operadores: entrega única',async()=>{
  const b={identity:'1122334455',name:'Otro comprador',numbers:['00010']};
  const r=await parallel(()=>call('assign',b,op1,randomUUID(),8871),()=>call('assign',b,op2,randomUUID(),8872),'00010');
  assert.deepEqual(r.map(x=>x.body.code).sort(),['ALREADY_ASSIGNED','ASSIGNED']);
 });
 await ok('Logout revoca la cuenta autenticada y tokens son individuales',async()=>{
  assert.equal((await call('logout',{},op1)).status,200);assert.equal((await call('me',undefined,op1)).status,401);
  assert.equal((await call('me',undefined,op2)).status,200);
 });
 await ok('Creación de cuenta individual y desactivación revocan permisos en la siguiente petición',async()=>{
  const data={username:'scanner.new',name:'Nueva operadora',password:'Temporary-strong-2026!',role:'operator'},key=randomUUID();
  const first=await call('users/create',data,admin,key);assert.equal(first.body.code,'USER_CREATED');
  assert.deepEqual(await call('users/create',data,admin,key),first);
  const createdToken=await call('login',{username:data.username,password:data.password});assert.equal(createdToken.status,200);
  const rows=(await call('users',undefined,admin)).body.users;
  const account=rows.find(u=>u.username===data.username);assert.ok(!('password_hash' in account));
  assert.equal((await call('users/status',{user_id:Number(account.id),active:false},admin)).body.code,'USER_UPDATED');
  assert.equal((await call('me',undefined,createdToken.body.token)).status,401);
  assert.equal((await binary('/api/index.php?r=qr-image&number=00003',createdToken.body.token)).status,401);
  assert.equal((await call('available-bands',undefined,createdToken.body.token)).status,401);
  assert.equal((await call('assign',{identity:'0012345678',name:'Comprador prueba',numbers:['00009']},createdToken.body.token)).status,401);
  assert.equal((await call('login',{username:data.username,password:data.password})).status,401);
  const own=rows.find(u=>u.username==='admin');
  assert.equal((await call('users/status',{user_id:Number(own.id),active:false},admin)).status,422);
 });
 await ok('Disponibilidad con huecos, menos de 15 restantes y lote completamente asignado',async()=>{
  const available=await call('available-bands',undefined,admin);
  assert.deepEqual(available.body.numbers,['00009',...Array.from({length:14},(_,i)=>String(i+11).padStart(5,'0'))]);
  const rest=Array.from({length:985},(_,i)=>i+9).filter(n=>n!==10).map(n=>String(n).padStart(5,'0'));
  for(let i=0;i<rest.length;i+=100){
   assert.equal((await call('assign',{identity:'0012345678',name:'Comprador prueba',numbers:rest.slice(i,i+100)},admin)).body.code,'ASSIGNED');
  }
  const last=Array.from({length:7},(_,i)=>String(i+994).padStart(5,'0'));
  assert.deepEqual((await call('available-bands',undefined,admin)).body.numbers,last);
  assert.equal((await call('assign',{identity:'0012345678',name:'Comprador prueba',numbers:last},admin)).body.code,'ASSIGNED');
  assert.deepEqual((await call('available-bands',undefined,admin)).body.numbers,[]);
 });
 const audit=JSON.parse(fixture('audit'));
 const report={date:new Date().toISOString(),database:metadata.version,passed:tests.length,tests,audit_rows:audit.audit.length,scope:'API PHP y transacciones InnoDB reales; dos procesos HTTP independientes. TLS simulado en fixture local. IP de origen local real 127.0.0.2 rechazada por PHP. Apache, HTTPS público y Android por datos móviles pendientes de infraestructura.'};
 writeFileSync(join(root,'docs/test-results.json'),JSON.stringify(report,null,2)+'\n');
 console.log('SUCCESS '+tests.length+' checks; '+audit.audit.length+' audit rows');
}catch(e){console.error(e);process.exitCode=1}
finally{
 for(const s of servers)s.kill();
 if(existsSync(join(root,'tests/runtime/config.php')))fixture('teardown');
}


