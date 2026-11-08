/** Formed multiblock engine geometry. Units are model pixels (16 per block); x runs along the engine, z across it, south (+z) is the working face. */
const models={},rigs={},emitters={};let p=[],g=null,rig=null,role_=null,em=null;
// Parts drawn while g is set belong to that moving piece; moving(name,motion,fn) records how the renderer moves it.
// Parts drawn inside role(kind,fn) carry role 'working' (the slices that take the era's working part) or 'outlet' (the north-face ducts' flanges).
const c=(name,material,from,to,rotation,origin)=>p.push({name,material,from,to,...(rotation?{rotation,origin}:{}),...(g?{group:g}:{}),...(role_?{role:role_}:{})});
const build=(id,fn)=>{p=[];rig={};em=[];g=null;role_=null;fn();models[id]=p;if(Object.keys(rig).length)rigs[id]=rig;if(em.length)emitters[id]=em;g=null;role_=null;};
const moving=(name,motion,fn)=>{rig[name]=motion;const prev=g;g=name;fn();g=prev;};
const role=(kind,fn)=>{const prev=role_;role_=kind;fn();role_=prev;};
// emit() records a particle point: at and dir in engine px, rate the chance per tick at full output.
const emit=(name,kind,at,dir,rate)=>{if(em.some(e=>e.name===name))throw new Error('duplicate emitter '+name);em.push({name,kind,at,dir,rate});};

// Chunky pass helpers: every visible piece at least 1 px on a 0.5 px grid; rivets, seams, tread and dial faces live in the textures.
// skin() gives the last cube per-face tiles: {south:'tile'} with world-aligned UVs, or {south:{tile,uv}} for a fixed region.
const skin=faces=>{p[p.length-1].faces=faces;};
// inset() marks the last cube as a recessed face (a bore or a window) that may be thinner than 1 px because only its front shows.
const inset=()=>{p[p.length-1].thinOk=true;};
const kOf=r=>Math.round(r*.41421356237*2)/2;
function octYc(name,mat,x,z,r,y0,y1){const k=kOf(r),s=(r-k)/Math.SQRT2;c(name+' core x',mat,[x-r,y0,z-k],[x+r,y1,z+k]);c(name+' core z',mat,[x-k,y0,z-r],[x+k,y1,z+r]);for(const sx of [-1,1])for(const sz of [-1,1])c(name+' bevel',mat,[x+sx*k-s,y0,z+sz*k-s],[x+sx*k+s,y1,z+sz*k+s],[0,45,0],[x+sx*k,(y0+y1)/2,z+sz*k]);}
function gaugeC(x,y,z){c('Gauge','brass',[x-4,y-4,z],[x+4,y+4,z+1]);skin({south:{tile:'gauge_small',uv:[0,0,8,8]}});c('Gauge pipe','brass',[x-.5,y-8,z],[x+.5,y-4,z+1]);}
function wheelXc(name,x0,x1,y,z,r){const t=2,k=kOf(r);
 c(name+' rim top','brass',[x0,y+r-t,z-k],[x1,y+r,z+k]);c(name+' rim bottom','brass',[x0,y-r,z-k],[x1,y-r+t,z+k]);c(name+' rim fore','brass',[x0,y-k,z-r],[x1,y+k,z-r+t]);c(name+' rim aft','brass',[x0,y-k,z+r-t],[x1,y+k,z+r]);
 const d=(r-t/2)/Math.SQRT2,h=k+.5;for(const sy of [-1,1])for(const sz of [-1,1]){const cy=y+sy*d,cz=z+sz*d;c(name+' rim diagonal','brass',[x0,cy-t/2,cz-h],[x1,cy+t/2,cz+h],[sy*sz>0?45:-45,0,0],[(x0+x1)/2,cy,cz]);}
 c(name+' spoke vertical','iron',[x0+.5,y-r+t,z-1],[x1-.5,y+r-t,z+1]);c(name+' spoke horizontal','iron',[x0+.5,y-1,z-r+t],[x1-.5,y+1,z+r-t]);
 for(const a of [45,-45])c(name+' spoke diagonal','iron',[x0+.5,y-1,z-r+t+1],[x1-.5,y+1,z+r-t-1],[a,0,0],[(x0+x1)/2,y,z]);
 c(name+' boss','dark',[x0-1,y-2,z-2],[x1+1,y+2,z+2]);c(name+' boss cap','edge',[x1+1,y-1,z-1],[x1+2,y+1,z+1]);}
function handwheelC(x,y,z,r=2.5){c('Valve stem','iron',[x-.5,y,z-.5],[x+.5,y+2,z+.5]);
 c('Handwheel rim','brass',[x-r,y+2,z-r],[x+r,y+3,z-r+1]);c('Handwheel rim','brass',[x-r,y+2,z+r-1],[x+r,y+3,z+r]);c('Handwheel rim','brass',[x-r,y+2,z-r+1],[x-r+1,y+3,z+r-1]);c('Handwheel rim','brass',[x+r-1,y+2,z-r+1],[x+r,y+3,z+r-1]);
 c('Handwheel spoke','brass',[x-r+1,y+2,z-.5],[x+r-1,y+3,z+.5]);c('Handwheel spoke','brass',[x-.5,y+2,z-r+1],[x+.5,y+3,z+r-1]);}
function octXc(name,mat,y,z,r,x0,x1){const k=kOf(r),s=(r-k)/Math.SQRT2;c(name+' core y',mat,[x0,y-r,z-k],[x1,y+r,z+k]);c(name+' core z',mat,[x0,y-k,z-r],[x1,y+k,z+r]);for(const sy of [-1,1])for(const sz of [-1,1])c(name+' bevel',mat,[x0,y+sy*k-s,z+sz*k-s],[x1,y+sy*k+s,z+sz*k+s],[45,0,0],[(x0+x1)/2,y+sy*k,z+sz*k]);}
function octZc(name,mat,x,y,r,z0,z1){const k=kOf(r),s=(r-k)/Math.SQRT2;c(name+' core x',mat,[x-r,y-k,z0],[x+r,y+k,z1]);c(name+' core y',mat,[x-k,y-r,z0],[x+k,y+r,z1]);for(const sx of [-1,1])for(const sy of [-1,1])c(name+' bevel',mat,[x+sx*k-s,y+sy*k-s,z0],[x+sx*k+s,y+sy*k+s,z1],[0,0,45],[x+sx*k,y+sy*k,(z0+z1)/2]);}
function railingC(x0,x1,z,y0=4,h=12,step=8){for(let x=x0;x<=x1+.01;x+=step){c('Railing post','brass',[x-.5,y0,z-.5],[x+.5,y0+h,z+.5]);c('Post cap','edge',[x-1,y0+h,z-1],[x+1,y0+h+1,z+1]);}for(const y of [y0+h-1,y0+h/2])c('Railing bar','brass',[x0,y,z-.5],[x1,y+1,z+.5]);}
// Oil burner port on a z face: brass ring with the flame standing half a pixel proud, and an air register lever.
function burnerPortC(x,y,z,r=3.5){octZc('Burner ring','brass',x,y,r,z,z+1.5);octZc('Oil flame','amber',x,y,r-1.5,z,z+2);
 c('Air register lever','iron',[x+r-.5,y-.5,z+.5],[x+r+2.5,y+.5,z+1.5]);c('Register knob','leather',[x+r+2,y-1,z+.5],[x+r+3,y+1,z+2]);}
// Lagged steam pipe along its longest axis: cream insulation, 1 px brass bands standing half a pixel proud.
function laggedPipeC(name,from,to,bandEvery=6){c(name,'cream',from,to);const ext=[0,1,2].map(i=>to[i]-from[i]),ax=ext.indexOf(Math.max(...ext));
 for(let v=from[ax]+2;v<to[ax]-1;v+=bandEvery)c(name+' band','brass',from.map((q,i)=>i===ax?v:q-.5),to.map((q,i)=>i===ax?v+1:q+.5));}
function oilBandsXc(x0,x1,y,z,h,step=3){for(let x=x0;x<x1;x+=step*2)c('Oil line hazard band','hazard',[x,y-.5,z-.5],[Math.min(x+step,x1),y+h+.5,z+h+.5]);}

// I · Steam, small: a 4 × 3 × 4 donkey engine. Vertical boiler and coal scuttle at the west end, twin-cylinder engine and flywheel at the east end, steam outlet on the north face.
build('engine_steam_small',()=>{
 // Bedplate, with tread plate painted on the apron
 c('Cast bedplate','dark',[0,0,2],[64,3,46]);c('Bedplate brass lip','brass',[0,2,45.5],[64,3,46.5]);c('Bedplate top plate','iron',[1,3,3],[63,4,45]);skin({up:'iron_tread'});
 for(let x=4;x<64;x+=8)c('Bedplate foot bolt','edge',[x-1,3,43.5],[x+1,5,45.5]);
 // Boiler shell: riveted plates are in the texture
 c('Boiler shell','iron',[2,4,8],[32,50,38]);skin({north:'iron_rivets',south:'iron_rivets',east:'iron_rivets',west:'iron_rivets'});
 for(const y of [16,30,44])c('Boiler band','brass',[1.5,y,7.5],[32.5,y+2,38.5]);
 c('Boiler crown','iron',[1,50,7],[33,52,39]);c('Boiler crown cap','brass',[3,52,9],[31,54,37]);
 // Firebox: a frame round a recessed fire, grate bars across it
 c('Firebox frame top','iron',[14,21,38],[30,23,40]);c('Firebox frame bottom','iron',[14,5,38],[30,7,40]);c('Firebox frame west','iron',[14,7,38],[16,21,40]);c('Firebox frame east','iron',[28,7,38],[30,21,40]);
 c('Fire','amber',[16,7,38],[28,21,39]);for(const x of [19.5,23.5])c('Grate bar','dark',[x,7,39],[x+1,21,40]);
 c('Ash sill','dark',[14,5,40],[30,6,41]);c('Door latch','edge',[28.5,12,40],[30.5,15,41]);for(const y of [8,18])c('Door hinge','iron',[13,y,38],[14,y+2,40]);
 emit('furnace_door','spark',[22,9,40],[0,0,1],.05);
 // Gauges on the boiler face and the builder's plate
 gaugeC(9,36,38);gaugeC(23,36,38);
 c('Builder plate','brass',[16,24,38],[28,28,39]);skin({south:{tile:'builder_plate',uv:[0,0,12,4]}});
 // Water gauge beside the firebox
 c('Water gauge backing','dark',[3,18,38],[7,30,39]);c('Water gauge top cock','brass',[2.5,28,38],[7.5,30,40]);c('Water gauge bottom cock','brass',[2.5,17.5,38],[7.5,19.5,40]);
 c('Water level','teal',[4,19.5,38.5],[6,24.5,40]);c('Gauge glass','cream',[4,24.5,38.5],[6,28,40]);
 c('Test cock','edge',[6,15,38],[7.5,16,40]);c('Test cock','edge',[3,13,38],[4.5,14,40]);
 // Smoke stack
 octYc('Smoke stack','dark',17,23,4.5,54,64);octYc('Stack collar','brass',17,23,5,54,56.5);octYc('Stack lip','iron',17,23,5,62.5,64);
 emit('stack','smoke',[17,64,23],[0,1,0],.4);
 // Coal scuttle in front of the boiler, heaped with coal
 c('Scuttle floor','dark',[1,4,39],[13,5,47]);
 c('Scuttle front','iron',[1,4,46],[13,12,47]);c('Scuttle west','iron',[1,4,39],[2,13,47]);c('Scuttle east','iron',[12,4,39],[13,13,47]);c('Scuttle back','iron',[1,4,38],[13,14,39]);
 c('Scuttle rim','brass',[.5,12,45.5],[13.5,13,47.5]);c('Scuttle handle','edge',[4,9,47],[10,10,48]);
 c('Coal heap','coal',[2,5,39],[12,13,46]);
 for(const [x,y,z,s] of [[4,14,41.5,3],[8,14,43.5,3],[10.5,13.5,40.5,2],[6,15.5,41,2]])c('Coal lump','coal',[x-s/2,y-s/2,z-s/2],[x+s/2,y+s/2,z+s/2],[0,x>7?22.5:-22.5,0],[x,y,z]);
 // Shovel stuck in the coal
 c('Shovel blade','iron',[8.5,9.5,42.5],[12.5,14.5,43.5],[0,0,-22.5],[10.5,12,43]);c('Shovel shaft','wood',[10,14,42.5],[11,27,43.5],[0,0,-22.5],[10.5,12,43]);c('Shovel grip','wood',[13.5,26,42.5],[17.5,27,43.5],[0,0,-22.5],[10.5,12,43]);
 // Washout hatch on the west face
 c('Washout hatch','iron',[1,7,17],[2,13,29]);c('Hatch strongback','dark',[0,9.5,16],[1,10.5,30]);
 // Crown fittings: safety valve, whistle, top hatch
 c('Safety valve body','brass',[6.5,54,12.5],[9.5,58,15.5]);c('Safety valve seat','edge',[6,57.5,12],[10,58.5,16]);c('Valve lever','iron',[7.5,58.5,13.5],[15.5,59.5,14.5]);c('Lever weight','dark',[13.5,57,12.5],[16,60,15.5]);c('Lever fulcrum','iron',[7,58.5,12.5],[8.5,60.5,15.5]);
 c('Whistle stem','brass',[7.5,54,29.5],[8.5,57,30.5]);c('Whistle bell','edge',[6.5,57,28.5],[9.5,61,31.5]);c('Whistle cap','brass',[7,61,29],[9,62,31]);
 emit('safety_valve','steam',[8,60.5,14],[0,1,0],.1);emit('whistle','steam',[8,62,30],[0,1,0],.1);
 c('Crown hatch','iron',[22,54,11],[29,55,17]);c('Hatch handle','edge',[24,55,13.5],[27,56,14.5]);
 // Boiler north face: feedwater line and check valve
 c('Feedwater pipe','brass',[24,5,5.5],[26,40,7.5]);c('Feedwater pipe foot','brass',[24,5,5.5],[33,7,7.5]);c('Check valve body','dark',[23,34,5],[27,38,8]);c('Check valve cap','edge',[23.5,38,5.5],[26.5,39,7.5]);
 for(const y of [12,24])c('Pipe clip','iron',[23.5,y,5],[26.5,y+1,8]);
 // Engine frame
 for(const x of [34,45.5,56]){c('Frame column','iron',[x,4,15],[x+3,30,18]);c('Frame column','iron',[x,4,30],[x+3,30,33]);c('Column foot','dark',[x-.5,4,14.5],[x+3.5,6,33.5]);}
 c('Entablature','dark',[34,30,14],[59,33,34]);c('Entablature brass edge','brass',[34,32,33.5],[59,33,34.5]);
 c('Crankcase','dark',[35,4,18],[58,10,30]);
 for(const x0 of [41,52.5])for(const ang of [45,-45])c('Cross brace','iron',[x0-6,16,33],[x0+6,18,34],[0,0,ang],[x0,17,33.5]);
 // Twin cylinders
 for(const x of [40.5,51.5]){const n=x<45?1:2,phase=n===1?0:90;role('working',()=>{
  octYc('Cylinder','teal',x,24,6.5,33,47);octYc('Cylinder foot flange','brass',x,24,7,33,35);octYc('Cylinder head flange','brass',x,24,7,46,48);octYc('Cylinder lagging band','brass',x,24,7,39.5,40.5);
  c('Cylinder cover','dark',[x-4,48,20],[x+4,49.5,28]);
  c('Valve chest','dark',[x-2.5,38,30.5],[x+2.5,45,33]);c('Valve chest cap','edge',[x-3,45,30],[x+3,46,33.5]);
  c('Lubricator body','brass',[x+1.5,49.5,22],[x+3.5,53,24]);c('Lubricator cap','edge',[x+1,53,21.5],[x+4,54,24.5]);
  c('Drain cock','edge',[x-.5,33.5,30.5],[x+.5,35,32.5]);c('Drain cock handle','iron',[x-2,34.5,32],[x+2,35.5,33]);
  for(const dx of [-3.5,2.5])c('Crosshead guide bar','edge',[x+dx,20,22.5],[x+dx+1,33,25.5]);
  // Moving gear: crank throw 3 about the shaft at y 17, connecting rod 7.5 to the crosshead pin at y 27.5
  moving('piston_'+n,{kind:'piston',crank:'crank',phase,throw:3,rod:7.5},()=>{c('Piston rod','iron',[x-1,27.5,23],[x+1,42,25]);c('Crosshead','edge',[x-2,26,22.5],[x+2,29,25.5]);c('Crosshead pin','iron',[x-2.5,27,23.5],[x+2.5,28,24.5]);});
  moving('conrod_'+n,{kind:'conrod',crank:'crank',phase,throw:3,rod:7.5,pivot:[x,27.5,24]},()=>{c('Connecting rod','iron',[x-1,20.5,23],[x+1,27.5,25]);c('Big end','brass',[x-1.5,18.5,22.5],[x+1.5,21.5,25.5]);c('Small end','brass',[x-1.5,26.5,23],[x+1.5,28.5,25]);});
  moving('valve_'+n,{kind:'slide',axis:'y',crank:'crank',phase:phase+90,throw:1.2},()=>{c('Valve rod','iron',[x+3,14,34],[x+4,38.5,35]);c('Eccentric strap','brass',[x+2.5,14,33.5],[x+5,18,35.5]);});
  c('Valve rod gland','edge',[x+2.5,37.5,33],[x+4.5,39,35]);
 });emit('drain_cock_'+n,'steam',[x,34,32.5],[0,0,1],.2);}
 for(const x of [37.5,46.5,57]){c('Main bearing pedestal','dark',[x-1.5,4,20],[x+1.5,15.5,28]);c('Bearing cap','brass',[x-2,18.5,20.5],[x+2,20,27.5]);}
 // Crankshaft, crank throws and flywheel turn together about x at y 17, z 24
 moving('crank',{kind:'spin',axis:'x',pivot:[0,17,24]},()=>{
  c('Crankshaft','iron',[34,15.5,22.5],[61,18.5,25.5]);
  for(const x of [40.5,51.5]){const up=x<45;for(const dx of [-2.5,1.5])c('Crank web','brass',[x+dx,15,22],[x+dx+1,up?21.5:19,up?26:28.5]);
   c('Crank pin','iron',up?[x-1.5,19,23]:[x-1.5,16,26],up?[x+1.5,21,25]:[x+1.5,18,28]);}
  wheelXc('Flywheel',59.5,62,17,24,13);
 });
 // Steam pipe from the boiler crown to the valve chests, with the flyball governor
 c('Steam pipe riser','brass',[28,50,30.5],[31,56,33.5]);c('Steam pipe elbow','edge',[27.5,53,30],[31.5,56.5,34]);
 c('Steam main','brass',[31,53,30.5],[53.5,56,33.5]);c('Steam main flange','edge',[36.5,52.5,30],[37.5,56.5,34]);c('Steam main end cap','edge',[53.5,52.5,30],[54.5,56.5,34]);
 for(const x of [40.5,51.5])c('Steam drop','brass',[x-1,46,31],[x+1,53,33]);
 handwheelC(33.5,56,32);
 c('Main pipe hanger','iron',[44,56,31.5],[45,58,32.5]);c('Governor pedestal','iron',[45.5,56,31.5],[46.5,57.5,32.5]);
 moving('governor',{kind:'spin',axis:'y',pivot:[46,0,32],speed:2},()=>{c('Governor spindle','iron',[45.5,57.5,31.5],[46.5,63,32.5]);c('Governor head','brass',[44.5,62,30.5],[47.5,63.5,33.5]);c('Governor collar','edge',[44.5,57.5,30.5],[47.5,58.5,33.5]);
  for(const s2 of [-1,1]){c('Governor arm','iron',[45.5,57.5,31.5],[46.5,62.5,32.5],[0,0,s2*-45],[46,62,32]);c('Governor ball','brass',[46+s2*3.5-1.5,57.5,30.5],[46+s2*3.5+1.5,60.5,33.5]);}});
 // Steam outlet on the north face, where ducts to the jet nozzles connect
 c('Outlet pipe','brass',[47,5,1.5],[53,11,18]);
 role('outlet',()=>{c('Outlet flange','edge',[45.5,10.5,0],[54.5,12.5,1.5]);c('Outlet flange','edge',[45.5,3.5,0],[54.5,5.5,1.5]);c('Outlet flange','edge',[45.5,5.5,0],[47.5,10.5,1.5]);c('Outlet flange','edge',[52.5,5.5,0],[54.5,10.5,1.5]);
 c('Outlet bore','dark',[47.5,5.5,1],[52.5,10.5,1.5]);inset();});
 for(const z of [7,13])c('Outlet pipe ring','edge',[46.5,4.5,z],[53.5,11.5,z+1]);
 handwheelC(50,11,9,2);
 // Oil can left on the apron
 c('Oil can','iron',[35.5,4,39.5],[38.5,7.5,42.5]);c('Oil can top','brass',[36,7.5,40],[38,8.5,42]);c('Oil can spout','brass',[37.5,7.5,40.5],[42,8.5,41.5],[0,0,22.5],[37.5,8,41]);
});

// Chunky steam-era pieces for the medium steam engine. h() snaps a derived size to the 0.5 px grid.
const h=v=>Math.round(v*2)/2;
// skinFrom() gives every cube added since index i0 the same per-face tiles.
const skinFrom=(i0,faces)=>{for(let i=i0;i<p.length;i++)p[i].faces=faces;};
// Furnace door: a 2 px iron frame round a recessed fire, two grate bars, ash sill and latch.
function furnaceDoorC(x0,x1,y0,y1,z){c('Furnace frame top','iron',[x0,y1-2,z],[x1,y1,z+2]);c('Furnace frame bottom','iron',[x0,y0,z],[x1,y0+2,z+2]);c('Furnace frame west','iron',[x0,y0+2,z],[x0+2,y1-2,z+2]);c('Furnace frame east','iron',[x1-2,y0+2,z],[x1,y1-2,z+2]);
 c('Fire','amber',[x0+2,y0+2,z],[x1-2,y1-2,z+1]);for(const b of [x0+3.5,x1-4.5])c('Grate bar','dark',[b,y0+2,z+1],[b+1,y1-2,z+2]);
 const ym=h((y0+y1)/2);c('Ash sill','dark',[x0,y0,z+2],[x1,y0+1,z+3]);c('Door latch','edge',[x1-1.5,ym-1.5,z+2],[x1+.5,ym+1.5,z+3]);}
// Vertical steam cylinder with flanges, lagging bands, valve chest, lubricator, piston rod, crosshead and crank.
function steamCylinderC(x,z,r,y0,y1,crankY,n,phase){const frontZ=z+r+2.5,a=h(r*.4),q=h(r*.62),L=h(r*.3);
 octYc('Cylinder','teal',x,z,r,y0,y1);octYc('Cylinder foot flange','brass',x,z,r+.5,y0,y0+2);octYc('Cylinder head flange','brass',x,z,r+.5,y1-1,y1+1);
 const lag=h(y0+(y1-y0)*.55);octYc('Cylinder lagging band','brass',x,z,r+.5,lag,lag+1);
 c('Cylinder cover','dark',[x-q,y1+1,z-q],[x+q,y1+2.5,z+q]);
 c('Valve chest','dark',[x-a,y0+4,z+r-1],[x+a,y1-3,frontZ]);c('Valve chest cap','brass',[x-a-.5,y1-3,z+r-1.5],[x+a+.5,y1-2,frontZ+.5]);
 c('Lubricator body','brass',[x+L,y1+2.5,z-1],[x+L+2,y1+6,z+1]);c('Lubricator cap','edge',[x+L-.5,y1+6,z-1.5],[x+L+2.5,y1+7,z+1.5]);
 c('Drain cock','edge',[x-.5,y0+.5,z+r],[x+.5,y0+2,z+r+2]);c('Drain cock handle','iron',[x-2,y0+1.5,z+r+1],[x+2,y0+2.5,z+r+2]);
 // Moving gear: crank throw 4 about the shaft at crankY, crosshead pin 6 below the cylinder foot
 const thr=4,xh=y0-6,rod=xh-(crankY+thr);for(const dx of [-3.5,2.5])c('Crosshead guide bar','edge',[x+dx,crankY+thr+3,z-1.5],[x+dx+1,y0-1,z+1.5]);
 moving('piston_'+n,{kind:'piston',crank:'crank',phase,throw:thr,rod},()=>{c('Piston rod','iron',[x-1,xh,z-1],[x+1,y0+8,z+1]);c('Crosshead','edge',[x-2.5,xh-2,z-1.5],[x+2.5,xh+2,z+1.5]);c('Crosshead pin','iron',[x-3,xh-.5,z-.5],[x+3,xh+.5,z+.5]);});
 moving('conrod_'+n,{kind:'conrod',crank:'crank',phase,throw:thr,rod,pivot:[x,xh,z]},()=>{c('Connecting rod','iron',[x-1,crankY+thr,z-1],[x+1,xh,z+1]);c('Big end','brass',[x-2,crankY+thr-2,z-2],[x+2,crankY+thr+2,z+2]);c('Small end','brass',[x-1.5,xh-1.5,z-1.5],[x+1.5,xh+1.5,z+1.5]);});
 moving('valve_'+n,{kind:'slide',axis:'y',crank:'crank',phase:phase+90,throw:1.6},()=>{c('Valve rod','iron',[x+a+.5,crankY+3,frontZ+.5],[x+a+1.5,y0+4,frontZ+1.5]);c('Eccentric strap','brass',[x+a,crankY+3,frontZ],[x+a+2.5,crankY+7,frontZ+2]);});}

// I · Steam, medium: a 7 × 4 × 6 triple-expansion engine. Scotch boiler with twin furnaces and a coal bunker at the west end, HP/IP/LP cylinders on A-frames and the flywheel at the east end, steam outlet on the north face.
build('engine_steam_medium',()=>{
 // Bedplate, with tread plate painted on the apron
 c('Cast bedplate','dark',[0,0,2],[112,3,62]);c('Bedplate brass lip','brass',[0,2,61.5],[112,3,62.5]);c('Bedplate top plate','iron',[1,3,3],[111,4,61]);skin({up:'iron_tread'});
 for(let x=8;x<112;x+=16)c('Bedplate foot bolt','edge',[x-1,3,59.5],[x+1,5,61.5]);
 // Scotch boiler lying fore and aft: riveted plates are in the texture
 for(const z of [12,44]){c('Boiler saddle','dark',[22,4,z],[56,12,z+4]);c('Saddle cap','iron',[23,12,z],[55,13,z+4]);}
 const shell=p.length;octZc('Boiler shell','iron',39,30,19,8,52);skinFrom(shell,{north:'iron_rivets',south:'iron_rivets',east:'iron_rivets',west:'iron_rivets',up:'iron_rivets',down:'iron_rivets'});
 for(const z of [22,36])octZc('Boiler band','brass',39,30,19.5,z,z+1.5);
 octZc('Boiler front plate','iron',39,30,18,52,53);octZc('Boiler back plate','iron',39,30,18,7,8);
 // Twin furnaces
 furnaceDoorC(25.5,36.5,13,25,53);furnaceDoorC(41.5,52.5,13,25,53);
 emit('furnace_door_1','spark',[31,17,55],[0,0,1],.05);emit('furnace_door_2','spark',[47,17,55],[0,0,1],.05);
 // Smokebox and doors above the furnaces
 c('Smokebox','dark',[31,31,53],[47,43,55]);c('Smokebox rim','iron',[30.5,42.5,53],[47.5,44,55.5]);
 for(const x0 of [31.5,39.5]){const west=x0<35;c('Smokebox door','iron',[x0,32,55],[x0+7,42,56]);c('Door dog','edge',[x0+3,36,56],[x0+4,38,57]);
  for(const y of [33.5,40.5])c('Door hinge','edge',[west?x0-1:x0+6.5,y-.5,54.5],[west?x0+.5:x0+8,y+.5,56]);}
 // Gauges, water glasses and the builder's plate
 gaugeC(33,48,52.5);gaugeC(45,48,52.5);
 for(const x of [23,53]){c('Water gauge backing','dark',[x-2,28,52.5],[x+2,41,53.5]);c('Water gauge top cock','brass',[x-2.5,40,52.5],[x+2.5,42,54.5]);c('Water gauge bottom cock','brass',[x-2.5,27,52.5],[x+2.5,29,54.5]);
  c('Water level','teal',[x-1,29,53],[x+1,35,54.5]);c('Gauge glass','cream',[x-1,35,53],[x+1,40,54.5]);}
 c('Builder plate','brass',[33,26,53],[45,30,54]);skin({south:{tile:'builder_plate',uv:[0,0,12,4]}});
 // Funnel
 c('Uptake','dark',[31,46,14],[47,54,30]);c('Uptake brass trim','brass',[30.5,53,13.5],[47.5,54.5,30.5]);
 octYc('Funnel','dark',39,22,6.5,54,96);octYc('Funnel base collar','brass',39,22,7,54,57);octYc('Funnel band','teal',39,22,7,86,90);octYc('Funnel lip','iron',39,22,7,94.5,96);
 emit('stack','smoke',[39,96,22],[0,1,0],.4);
 // Boiler crown: steam dome, safety valves, whistle
 octYc('Steam dome','dark',48,34,4.5,46,53);octYc('Dome cap','brass',48,34,5,52,54);
 for(const x of [26,31]){c('Safety valve body','brass',[x-1.5,48,32],[x+1.5,53,35]);c('Safety valve seat','edge',[x-2,52.5,31.5],[x+2,53.5,35.5]);}
 c('Valve lever','iron',[24.5,53.5,33],[33.5,54.5,34]);c('Lever weight','dark',[22,52,32],[25,55,35]);
 c('Whistle stem','brass',[55.5,46,25.5],[56.5,52,26.5]);c('Whistle bell','edge',[54.5,52,24.5],[57.5,57,27.5]);c('Whistle cap','brass',[55,57,25],[57,58,27]);
 emit('safety_valve_1','steam',[26,54.5,33.5],[0,1,0],.1);emit('safety_valve_2','steam',[31,54.5,33.5],[0,1,0],.1);emit('whistle','steam',[56,58,26],[0,1,0],.1);
 // Coal bunker in front of the boiler's west flank: plank walls, brass straps, heaped coal and a shovel
 c('Bunker floor','dark',[1,4,40],[21,5,61]);
 for(const [a,b] of [[[1,4,60],[21,18,61]],[[1,4,40],[2,20,61]],[[20,4,52],[21,18,61]]])c('Bunker plank wall','wood',a,b);
 for(const x of [1,10,20])c('Bunker corner strap','brass',[x,4,60.5],[x+1,18.5,61.5]);c('Bunker rim','brass',[.5,18,60.5],[21.5,19,61.5]);
 c('Coal heap','coal',[2,5,41],[20,16,60]);
 for(const [x,y,z,s] of [[4,17,44,4],[8.5,17.5,43,4],[12,17,46,4],[16,16.5,48,3],[6,18,50,3],[11,18,55,3],[9.5,19.5,47.5,3]])c('Coal lump','coal',[x-s/2,y-s/2,z-s/2],[x+s/2,y+s/2,z+s/2],[0,((x*7|0)%2)?22.5:-22.5,0],[x,y,z]);
 c('Shovel blade','iron',[14.5,14.5,52.5],[18.5,19.5,53.5],[0,0,-22.5],[16.5,17,53]);c('Shovel shaft','wood',[16,19,52.5],[17,33,53.5],[0,0,-22.5],[16.5,17,53]);c('Shovel grip','wood',[20,32,52.5],[24,33,53.5],[0,0,-22.5],[16.5,17,53]);
 // Engine frame: A-frame columns and entablature
 for(const x of [60,74,88,103])for(const z of [18,43]){c('Frame column','iron',[x,4,z],[x+3.5,52,z+3.5]);c('Column foot','dark',[x-1,4,z-1],[x+4.5,7,z+4.5]);c('Column capital','brass',[x-.5,50,z-.5],[x+4,52,z+4]);}
 for(const x0 of [69,83,97])for(const ang of [45,-45])c('Cross brace','iron',[x0-9,27,46.5],[x0+9,29,47.5],[0,0,ang],[x0,28,47]);
 c('Entablature','dark',[59,52,17],[107,56,47]);c('Entablature brass edge','brass',[59,55,46.5],[107,56,47.5]);c('Entablature brass edge','brass',[59,55,16.5],[107,56,17.5]);
 c('Crankcase','dark',[61,4,22],[106,12,43]);for(let x=64;x<104;x+=9)c('Crankcase door','iron',[x,6,42.5],[x+4,11,43.5]);
 // HP, IP and LP cylinders
 role('working',()=>{steamCylinderC(67,32,5,56,76,27,1,0);steamCylinderC(81,32,6.5,56,76,27,2,180);steamCylinderC(96.5,32,8.5,56,76,27,3,90);});
 for(const [n,x,r] of [[1,67,5],[2,81,6.5],[3,96.5,8.5]])emit('drain_cock_'+n,'steam',[x,57,32+r+2],[0,0,1],.2);
 for(const x of [62,74.5,88.5,104]){c('Main bearing pedestal','dark',[x-2,4,26],[x+2,24.5,38]);c('Bearing cap','brass',[x-2,29.5,27],[x+2,31,37]);}
 // Crankshaft, throws at 0, 180 and 90 degrees, and the flywheel turn together about x at y 27, z 32
 moving('crank',{kind:'spin',axis:'x',pivot:[0,27,32]},()=>{c('Crankshaft','iron',[60,25,30],[110,29,34]);
  for(const [x,ph] of [[67,0],[81,180],[96.5,90]]){const py=27+4*Math.round(Math.cos(ph*Math.PI/180)),pz=32+4*Math.round(Math.sin(ph*Math.PI/180));
   for(const dx of [-3,2])c('Crank web','brass',[x+dx,Math.min(27,py)-2,Math.min(32,pz)-2],[x+dx+1,Math.max(27,py)+2,Math.max(32,pz)+2]);
   c('Crank pin','iron',[x-2,py-1,pz-1],[x+2,py+1,pz+1]);}
  wheelXc('Flywheel',106.5,109.5,27,32,22.5);});
 // Steam main from the dome to the HP cylinder, receivers HP to IP to LP
 c('Steam riser','brass',[46.5,53,32.5],[49.5,82,35.5]);c('Riser elbow','edge',[46,79,32],[50,83,36]);
 c('Steam main','brass',[49.5,79,32.5],[67,82,35.5]);c('Main flange','edge',[56,78.5,32],[57,82.5,36]);c('Main drop','brass',[65.5,76,32.5],[68.5,82,35.5]);handwheelC(53,82,34,2.5);
 c('HP-IP receiver','brass',[69,78,29],[79,80.5,31.5]);for(const x of [69,79])c('Receiver leg','brass',[x-1,75,29],[x+1,80.5,31.5]);
 c('IP-LP receiver','brass',[83,80,29],[94,82.5,31.5]);for(const x of [83,94])c('Receiver leg','brass',[x-1.5,75,29],[x+1.5,82.5,31.5]);
 for(const x of [74,88.5])c('Receiver flange','edge',[x-.5,77.5,28.5],[x+.5,83,32]);
 // Flyball governor
 c('Governor pedestal','dark',[59.5,56,40],[63.5,58,44]);
 moving('governor',{kind:'spin',axis:'y',pivot:[61.5,0,42],speed:2},()=>{c('Governor spindle','iron',[61,58,41.5],[62,68,42.5]);c('Governor head','brass',[60,67,40.5],[63,68.5,43.5]);c('Governor collar','edge',[60,61.5,40.5],[63,62.5,43.5]);
  for(const s2 of [-1,1]){c('Governor arm','iron',[61,62,41.5],[62,67.5,42.5],[0,0,s2*-45],[61.5,67,42]);c('Governor ball','brass',[61.5+s2*4-1.5,61.5,40.5],[61.5+s2*4+1.5,64.5,43.5]);}});
 // Catwalk railing along the working face of the engine
 railingC(58,110,58,4,13,13);
 // Steam outlet on the north face, where ducts to the jet nozzles connect
 c('Outlet trunk','brass',[86,6,1.5],[98,18,22]);for(const z of [8,15])c('Outlet ring','edge',[85.5,5.5,z],[98.5,18.5,z+1]);
 role('outlet',()=>{c('Outlet flange','edge',[84,17,0],[100,20,1.5]);c('Outlet flange','edge',[84,4,0],[100,7,1.5]);c('Outlet flange','edge',[84,7,0],[87,17,1.5]);c('Outlet flange','edge',[97,7,0],[100,17,1.5]);
 c('Outlet bore','dark',[87,7,1],[97,17,1.5]);inset();});
 handwheelC(92,18,11,3);
 // Oil can on the apron
 c('Oil can','iron',[62.5,4,52.5],[65.5,8,55.5]);c('Oil can top','brass',[63,8,53],[65,9,55]);c('Oil can spout','brass',[64.5,8,53.5],[69.5,9,54.5],[0,0,22.5],[64.5,8.5,54]);
});


// Ring of four 1 px bars in a z plane, with a cross of spokes: a handwheel standing upright on a face.
function wheelZC(x,y,z,r){c('Wheel rim','brass',[x-r,y+r-1,z],[x+r,y+r,z+1]);c('Wheel rim','brass',[x-r,y-r,z],[x+r,y-r+1,z+1]);c('Wheel rim','brass',[x-r,y-r+1,z],[x-r+1,y+r-1,z+1]);c('Wheel rim','brass',[x+r-1,y-r+1,z],[x+r,y+r-1,z+1]);
 c('Wheel spoke','brass',[x-r+1,y-.5,z],[x+r-1,y+.5,z+1]);c('Wheel spoke','brass',[x-.5,y-r+1,z],[x+.5,y+r-1,z+1]);c('Wheel boss','edge',[x-1,y-1,z+1],[x+1,y+1,z+2]);}

// II · Turbine, medium: a 7 × 4 × 5 oil-fired geared turbine. Oil day tank and boiler at the west end, turbine casing in the middle, reduction gearbox and exhaust trunk at the east end; exhaust outlet on the north face.
build('engine_turbine_medium',()=>{
 // Bedplate with tread plate and floor gratings painted on
 c('Cast bedplate','dark',[0,0,2],[112,3,62]);c('Bedplate brass lip','brass',[0,2,61.5],[112,3,62.5]);c('Bedplate top plate','iron',[1,3,3],[111,4,61]);skin({up:'iron_tread'});
 for(const x0 of [30,52,74,96]){c('Floor grating','dark',[x0,4,55],[x0+14,5,60]);skin({up:'gunmetal_grille'});}
 // Oil day tank with sight glass, filler, vent and inlet, standing forward so the oil reads from the working side
 const tz=44,tf=tz+11;
 octYc('Oil tank','dark',13,tz,11,4,64);for(const y of [5,32,58])octYc('Tank band','brass',13,tz,11.5,y,y+1.5);
 octYc('Tank crown','iron',13,tz,9,64,67);c('Tank filler','brass',[10.5,67,tz-2.5],[15.5,70,tz+2.5]);c('Filler cap handle','edge',[10.5,70,tz-.5],[15.5,71,tz+.5]);
 c('Vent pipe','iron',[19,64,tz-8],[21,76,tz-6]);c('Vent cowl','brass',[17.5,76,tz-9.5],[22.5,78,tz-4.5]);
 c('Sight glass frame','brass',[9.5,12,tf],[16.5,60,tf+1.5]);c('Oil column','amber',[11,14,tf+1],[15,43,tf+2]);c('Oil meniscus','dark',[11,43,tf+1],[15,44,tf+2]);c('Sight glass','cream',[11,44,tf+1],[15,58,tf+2]);
 for(const y of [18,34,50])c('Level mark','dark',[17,y,tf],[18.5,y+1,tf+1]);
 c('Drain cock','brass',[4,6,tf-1],[7,9,tf+2]);handwheelC(5.5,9,tf+.5,2);c('Drip tray','dark',[1,4,tf+1],[12,5,61]);c('Spilt oil','amber',[2,5,tf+2],[11,5.5,60]);inset();
 emit('drip_tray','drip',[5.5,6,tf+1.5],[0,-1,0],.02);
 c('Oil warning plate','hazard',[17.5,30,tf-.5],[22,34,tf+.5]);
 // Fluid inlet on the tank's west face, for pipes from outside: a flange ring round a recessed bore
 c('Inlet stub','iron',[1,14,tz-4],[2.5,22,tz+4]);for(const y of [15.5,19.5])c('Inlet hazard band','hazard',[1,y,tz-4.5],[2.5,y+1.5,tz+4.5]);
 c('Inlet flange','edge',[0,21,tz-5],[1,23,tz+5]);c('Inlet flange','edge',[0,13,tz-5],[1,15,tz+5]);c('Inlet flange','edge',[0,15,tz-5],[1,21,tz-3]);c('Inlet flange','edge',[0,15,tz+3],[1,21,tz+5]);
 c('Inlet bore','dark',[.5,15,tz-3],[1,21,tz+3]);inset();
 // Oil feed from the tank to the burners
 c('Oil feed line','dark',[23,8.5,tz-1.5],[27,11.5,tz+1.5]);c('Oil line hazard band','hazard',[25,8,tz-2],[26,12,tz+2]);c('Feed valve','leather',[22.5,8,tz-2],[24.5,12,tz+2]);handwheelC(23.5,12,tz,2);
 // Oil-fired boiler casing: enamelled panels are in the texture
 c('Boiler casing','cream',[26,4,10],[56,54,54]);skin({north:'cream_plate',south:'cream_plate',east:'cream_plate',west:'cream_plate'});
 c('Casing crown','cream',[28,54,12],[54,58,52]);c('Crown cap','brass',[30,58,14],[52,59,50]);c('Casing plinth','dark',[25,4,9],[57,7,55]);
 for(const [z0,z1] of [[53.5,54.5],[9.5,10.5]]){for(const [x0,x1] of [[25.5,27],[55,56.5]])c('Casing corner trim','brass',[x0,7,z0],[x1,54,z1]);for(const y of [30,52.5])c('Casing trim','brass',[25.5,y,z0],[56.5,y+1.5,z1]);}
 // Three burner ports and the gauge board
 for(const [n,x] of [[1,32],[2,41],[3,50]]){burnerPortC(x,20,54,4);emit('burner_port_'+n,'spark',[x,20,56],[0,0,1],.08);}
 c('Gauge board','dark',[30,36,54],[52,48,55]);c('Gauge board rim','brass',[29.5,47.5,54],[52.5,48.5,55.5]);gaugeC(35,42,55);gaugeC(47,42,55);
 c('Water level','teal',[40,37,55],[42,42,56]);c('Water glass','cream',[40,42,55],[42,47,56]);
 for(const x of [37,45])c('Indicator lamp','amber',[x-1,25,54],[x+1,27,55]);
 // Turbine casing lying along the engine
 for(const x of [60,82]){c('Turbine pedestal','dark',[x,4,22],[x+6,18,42]);c('Pedestal cap','brass',[x-.5,17,21.5],[x+6.5,18,42.5]);}
 role('working',()=>{octXc('Turbine casing','teal',30,32,13,58,88);for(const x of [58.5,72.5,86.5])octXc('Casing flange','brass',30,32,13.5,x,x+1);
 octXc('Turbine end cone','iron',30,32,9,88,92);octXc('Steam chest','iron',30,32,8,54,58);
 c('Casing top joint','brass',[58,42.5,31.5],[88,43.5,32.5]);for(const y of [24,36])c('Steam chest bolt ring','brass',[54.5,y,24.5],[57.5,y+1,39.5]);
 // Inspection window showing the blade stages; the tips scroll upward, one step of 1.5 px per cycle
 c('Window frame top','brass',[61,35.5,44.5],[85,37,46]);c('Window frame bottom','brass',[61,24,44.5],[85,25.5,46]);c('Window frame west','brass',[61,25.5,44.5],[62.5,35.5,46]);c('Window frame east','brass',[83.5,25.5,44.5],[85,35.5,46]);
 c('Window recess','dark',[62.5,25.5,44],[83.5,35.5,44.5]);inset();c('Rotor shaft','iron',[62.5,30,44.5],[83.5,31,45]);inset();
 const stages=[...Array(8)].map((_,i)=>[63.5+i*2.5,3+i*.5]);
 for(const [x,h] of stages){c('Blade stage','brass',[x,30.5-h,44.5],[x+1,30.5+h,45]);inset();}
 moving('blades',{kind:'scroll',axis:'y',distance:1.5,cycles:8},()=>{for(const [x,h] of stages)for(let y=30.5-h;y<30.5+h-1;y+=1.5){c('Blade tip','edge',[x-.5,y,45],[x+1.5,y+1,45.5]);inset();}});});
 // Reduction gearbox with its great gear case
 c('Gearbox','dark',[89,4,12],[109,46,52]);c('Gearbox lid','iron',[88.5,45,11.5],[109.5,47,52.5]);for(const y of [12,32])c('Gearbox band','brass',[88.5,y,11.5],[109.5,y+1.5,52.5]);
 octZc('Gear case','iron',99,25,12.5,52,54);octZc('Gear case rim','brass',99,25,13,52,53);octZc('Gear face','dark',99,25,10.5,53.5,54.5);
 // Teeth are on-grid cubes turned about the gear centre, so 16 of them sit 22.5 degrees apart
 moving('gear',{kind:'spin',axis:'z',pivot:[99,25,0],speed:.5},()=>{
  for(const [dx,dy] of [[1,0],[0,1],[-1,0],[0,-1]])for(const a of [0,22.5,45,-22.5]){const tx=99+dx*9.5,ty=25+dy*9.5;c('Gear tooth','brass',[tx-1,ty-1,54.5],[tx+1,ty+1,55.5],a?[0,0,a]:undefined,a?[99,25,55]:undefined);}
  octZc('Gear hub','brass',99,25,3,54.5,56);c('Hub cap','edge',[98,24,56],[100,26,57]);
  c('Gear spoke','iron',[91,24.5,54.5],[107,25.5,55.5]);c('Gear spoke','iron',[98.5,17,54.5],[99.5,33,55.5]);for(const a of [45,-45])c('Gear spoke','iron',[91,24.5,54.5],[107,25.5,55.5],[0,0,a],[99,25,55]);});
 c('Inspection cover','iron',[91,36,52],[97,42,53]);c('Oil sight cup','brass',[103,38,52],[106,42,54]);c('Cup glass','amber',[103.5,38.5,54],[105.5,41,54.5]);inset();
 // Lagged steam pipes from the boiler crown to the steam chest
 laggedPipeC('Steam riser',[38,59,26],[42,72,30]);laggedPipeC('Steam riser',[44,59,34],[48,68,38]);
 laggedPipeC('Steam main',[38,72,26],[62,76,30]);laggedPipeC('Steam main',[44,68,34],[58,72,38]);
 laggedPipeC('Steam drop',[58,40,34],[62,72,38]);c('Drop elbow','brass',[57.5,68,33.5],[62.5,72.5,38.5]);c('Main elbow','brass',[37.5,71.5,25.5],[42.5,76.5,30.5]);
 laggedPipeC('Steam drop',[62,43,26],[66,76,30]);c('Drop elbow','brass',[61.5,72,25.5],[66.5,76.5,30.5]);
 handwheelC(50,76,28,2.5);
 emit('pipe_joint_1','steam',[40,76.5,28],[0,1,0],.05);emit('pipe_joint_2','steam',[60,72.5,36],[0,1,0],.05);
 // Exhaust trunk rising from the gearbox and turning north to the outlet; riveted plating is in the texture
 c('Exhaust trunk riser','iron',[92,47,18],[106,62,32]);skin({south:'iron_rivets',east:'iron_rivets',west:'iron_rivets'});
 c('Exhaust trunk bend','iron',[92,62,2],[106,76,32]);skin({south:'iron_rivets',east:'iron_rivets',west:'iron_rivets',up:'iron_rivets'});
 for(const y of [52,58])c('Trunk rib','dark',[91.5,y,17.5],[106.5,y+1.5,32.5]);for(const z of [10,20])c('Trunk rib','dark',[91.5,61.5,z],[106.5,76.5,z+1.5]);
 role('outlet',()=>{c('Outlet flange','edge',[90,75,0],[108,78,2]);c('Outlet flange','edge',[90,60,0],[108,63,2]);c('Outlet flange','edge',[90,63,0],[93,75,2]);c('Outlet flange','edge',[105,63,0],[108,75,2]);c('Outlet bore','dark',[93,63,1],[105,75,2]);});
 // Throttle stand with its upright wheel
 c('Throttle stand','dark',[66,4,48],[74,22,53]);c('Stand top','brass',[65.5,22,47.5],[74.5,23,53.5]);c('Stand plinth','iron',[65,4,47],[75,6,54]);
 c('Throttle column','iron',[69,23,49],[71,30,52]);wheelZC(70,30,52,5);
 gaugeC(70,14,53);c('Stand lamp','amber',[67,19,53],[68.5,21,54]);c('Stand lamp','amber',[71.5,19,53],[73,21,54]);
 c('Turbine thermometer','brass',[76,43,36],[78,48,38]);c('Thermometer bulb','cream',[76.5,44,38],[77.5,47.5,38.5]);inset();
 c('Gland drain','iron',[90,10,40],[92,12,48]);c('Drain funnel','brass',[89.5,4,46],[92.5,7,49]);
 emit('gland_drain','steam',[91,7,47.5],[0,1,0],.1);
 // North faces: access door, blowdown valve, gearbox access plate and breather
 c('Access door','iron',[33,8,9],[49,27,10]);c('Door dog','edge',[46,16,8],[48,19,9]);for(const y of [10,23])c('Door hinge','edge',[32,y,8.5],[34,y+2,10]);
 c('Blowdown valve','brass',[38,4,7],[42,8,10]);handwheelC(40,8,8.5,2);
 c('Gearbox access plate','iron',[93,14,11],[105,30,12]);skin({north:'iron_rivets'});
 c('Breather','brass',[104,47,14],[107,51,17]);c('Breather cap','edge',[103.5,51,13.5],[107.5,52,17.5]);
 // Railing along the turbine's working face
 railingC(58,110,61,4,12,8.5);
});


// Chunky oil day tank: octagonal tank with brass bands, crown and filler; a sight glass on the given side shows the oil level.
function oilTankC(x,z,r,y1,side='south'){octYc('Oil tank','dark',x,z,r,4,y1);for(const y of [5,(4+y1)/2,y1-6]){const b=Math.round(y*2)/2;octYc('Tank band','brass',x,z,r+.5,b,b+1.5);}
 c('Tank crown','iron',[x-r+3,y1,z-r+3],[x+r-3,y1+3,z+r-3]);c('Tank filler','brass',[x-2.5,y1+3,z-2.5],[x+2.5,y1+6,z+2.5]);c('Filler cap handle','edge',[x-2.5,y1+6,z-.5],[x+2.5,y1+7,z+.5]);
 const top=y1-8,lvl=Math.round((4+(y1-4)*.55)*2)/2;
 if(side==='south'){const f=z+r;c('Sight glass frame','brass',[x-3.5,10,f],[x+3.5,top+2,f+1]);c('Oil column','amber',[x-2,12,f+.5],[x+2,lvl,f+1.5]);c('Sight glass','cream',[x-2,lvl,f+.5],[x+2,top,f+1.5]);for(let y=16;y<top;y+=12)c('Level mark','dark',[x+3.5,y,f],[x+5,y+1,f+1]);}
 else{const f=x-r;c('Sight glass frame','brass',[f-1,10,z-3.5],[f,top+2,z+3.5]);c('Oil column','amber',[f-1.5,12,z-2],[f-.5,lvl,z+2]);c('Sight glass','cream',[f-1.5,lvl,z-2],[f-.5,top,z+2]);}}
// Boiler burner port: octagonal brass ring, square flame standing half a pixel proud, air register lever.
function boilerPortC(x,y,z,r=4){octZc('Burner ring','brass',x,y,r,z,z+1.5);c('Oil flame','amber',[x-2,y-2,z],[x+2,y+2,z+2]);
 c('Air register lever','iron',[x+r-.5,y-.5,z+.5],[x+r+2.5,y+.5,z+1.5]);c('Register knob','leather',[x+r+2,y-1,z+.5],[x+r+3,y+1,z+2]);}
// Small valve wheel lying flat: stem and a square brass rim.
function valveWheelC(x,y,z){c('Valve stem','iron',[x-.5,y,z-.5],[x+.5,y+2,z+.5]);for(const d of [-1,1]){c('Handwheel rim','brass',[x-2,y+2,z+d*1.5-.5],[x+2,y+3,z+d*1.5+.5]);c('Handwheel rim','brass',[x+d*1.5-.5,y+2,z-1],[x+d*1.5+.5,y+3,z+1]);}}
// Chunky engine-order telegraph on a pedestal, dial facing south.
function telegraphC(x,y,z){c('Telegraph pedestal','brass',[x-1.5,y,z-1.5],[x+1.5,y+12,z+1.5]);c('Pedestal foot','dark',[x-3,y,z-3],[x+3,y+1.5,z+3]);c('Pedestal collar','edge',[x-2,y+8,z-2],[x+2,y+9,z+2]);
 octZc('Telegraph drum','brass',x,y+17,5,z-2.5,z+2.5);c('Telegraph dial','brass',[x-4,y+13,z+2],[x+4,y+21,z+3]);skin({south:{tile:'telegraph_dial',uv:[0,0,8,8]}});
 c('Telegraph handle','brass',[x+4.5,y+16.5,z-.5],[x+7.5,y+17.5,z+.5]);c('Handle grip','edge',[x+6.5,y+14,z-1],[x+8,y+20,z+1]);c('Telegraph cap','edge',[x-2,y+22,z-2],[x+2,y+23,z+2]);}

// II · Turbine, large: an 11 × 5 × 6 ocean-liner turbine plant. Twin oil tanks and twin boilers at the west end, HP and LP turbines behind a raised catwalk, double reduction gearbox and twin exhaust trunks at the east end; exhaust outlets on the north face.
build('engine_turbine_large',()=>{
 // Bedplate with tread plate painted on, and floor gratings
 c('Cast bedplate','dark',[0,0,2],[176,3,78]);c('Bedplate brass lip','brass',[0,2,77.5],[176,3,78.5]);c('Bedplate top plate','iron',[1,3,3],[175,4,77]);skin({up:'iron_tread'});
 for(const x0 of [22,40,58]){c('Floor grating','dark',[x0,4,68],[x0+14,5,76]);skin({up:'gunmetal_grille'});}
 // Twin oil tanks
 oilTankC(11,62,9.5,70,'south');oilTankC(11,36,9.5,70,'west');
 c('Tank cross walk','iron',[2,70,44],[20,71,54]);skin({up:'iron_tread'});
 // Oil manifold from the tanks to the boilers, hazard banded, with valve wheels
 octXc('Oil manifold','dark',10,52,1.5,20,80);oilBandsXc(21,79,8.5,50.5,3,3);
 for(const x of [26,38,54,66]){c('Burner feed valve','leather',[x-1,8,50],[x+1,13,54]);valveWheelC(x,13,52);}
 octZc('Tank outlet','dark',20.5,10,1.5,45.5,52);
 // No drip tray on this plant: the oil drips from under the tank outlet
 emit('oil_drip','drip',[20.5,8.5,48.5],[0,-1,0],.02);
 // Fluid inlet on the west face: flange frame round a recessed bore
 c('Fluid inlet stub','iron',[1,14,58],[3,24,66]);
 c('Inlet flange','edge',[0,23,57],[1,25,67]);c('Inlet flange','edge',[0,13,57],[1,15,67]);c('Inlet flange','edge',[0,15,57],[1,23,59]);c('Inlet flange','edge',[0,15,65],[1,23,67]);
 c('Inlet bore','dark',[.5,15,59],[1,23,65]);inset();
 for(const y of [16.5,20.5])c('Inlet hazard band','hazard',[1,y,57.5],[2,y+1.5,66.5]);
 // Twin oil-fired boilers, liner colours: teal plinth, cream casing, brass trim
 for(const bx of [24,52]){
  c('Boiler plinth','teal',[bx,4,20],[bx+26,16,66]);c('Boiler casing','cream',[bx+.5,16,20.5],[bx+25.5,78,65.5]);c('Boiler crown','teal',[bx+1.5,78,21.5],[bx+24.5,82,64.5]);c('Crown trim','brass',[bx+1,81.5,21],[bx+25,82.5,65]);
  for(const y of [15.5,52,77.5])c('Casing trim','brass',[bx,y,65.5],[bx+26,y+1.5,66.5]);for(const x of [bx,bx+24.5])c('Corner trim','brass',[x,4,65.5],[x+1.5,82,66.5]);
  for(const px of [bx+7.5,bx+18.5])for(const py of [24,35,46]){boilerPortC(px,py,65.5,4);emit(`burner_port_${bx}_${px}_${py}`,'spark',[px,py,67.5],[0,0,1],.05);}
  c('Gauge board','dark',[bx+3,57,65.5],[bx+23,73,66.5]);c('Gauge board rim','brass',[bx+2.5,72.5,65.5],[bx+23.5,73.5,67]);
  gaugeC(bx+7.5,66,66.5);gaugeC(bx+18.5,66,66.5);
  c('Water level','teal',[bx+12.5,58,66.5],[bx+14,65,67.5]);c('Water glass','cream',[bx+12.5,65,66.5],[bx+14,72,67.5]);
  for(const x of [bx+6,bx+20])c('Indicator lamp','amber',[x-1,59,66.5],[x+1,60.5,67.5]);
  c('Uptake trunk','iron',[bx+6,82,30],[bx+20,96,44]);skin({north:'iron_rivets',south:'iron_rivets',east:'iron_rivets',west:'iron_rivets'});c('Uptake band','brass',[bx+5.5,86,29.5],[bx+20.5,87.5,44.5]);
  // North side: trims, access door and blowdown valve
  for(const y of [15.5,52,77.5])c('North casing trim','brass',[bx,y,19.5],[bx+26,y+1.5,20.5]);for(const x of [bx,bx+24.5])c('North corner trim','brass',[x,4,19.5],[x+1.5,82,20.5]);
  c('Door frame','brass',[bx+6.5,19.5,19.5],[bx+19.5,44.5,20.5]);c('Boiler access door','iron',[bx+7,20,18.5],[bx+19,44,19.5]);c('Door dog','edge',[bx+16,31,17.5],[bx+18,34,18.5]);for(const y of [22,40])c('Door hinge','edge',[bx+6,y,18],[bx+8,y+1.5,19.5]);
  c('Blowdown valve','brass',[bx+11,4,17],[bx+15,8,20]);valveWheelC(bx+13,8,18.5);
 }
 // HP and LP turbines
 for(const x of [84,102,112,138]){c('Turbine pedestal','dark',[x,4,36],[x+6,16,56]);c('Pedestal cap','brass',[x-.5,15,35.5],[x+6.5,16,56.5]);}
 role('working',()=>{
 octXc('HP casing','teal',28,46,11,82,106);for(const x of [82.5,104.5])octXc('HP flange','brass',28,46,11.5,x,x+1.5);octXc('HP end cone','iron',28,46,7,106,110);octXc('HP steam chest','iron',28,46,7,79,82);
 octXc('LP casing','teal',32,46,16,110,142);for(const x of [110.5,140.5])octXc('LP flange','brass',32,46,16.5,x,x+1.5);octXc('LP end cone','iron',32,46,10,142,145);
 c('HP to LP shaft','iron',[106,27,45],[112,29,47]);
 // Inspection windows: brass frame, dark recess, blade tips scrolling past (1 px tips every 1.5 px, so the 1.5 px scroll loops)
 for(const [x0,x1,cy,r,n] of [[85,103,28,11,6],[113,139,32,16,8]]){const fz=46+r,hw=Math.round(r*.45*2)/2;
  c('Window frame top','brass',[x0,cy+hw,fz-.5],[x1,cy+hw+1.5,fz+1.5]);c('Window frame bottom','brass',[x0,cy-hw-1.5,fz-.5],[x1,cy-hw,fz+1.5]);
  c('Window frame end','brass',[x0,cy-hw,fz-.5],[x0+1.5,cy+hw,fz+1.5]);c('Window frame end','brass',[x1-1.5,cy-hw,fz-.5],[x1,cy+hw,fz+1.5]);
  c('Window recess','dark',[x0+1.5,cy-hw,fz-1],[x1-1.5,cy+hw,fz+.5]);
  c('Rotor shaft','iron',[x0+1.5,cy-.5,fz+.5],[x1-1.5,cy+.5,fz+1]);inset();
  const step=(x1-x0-4)/n,stage=i=>[x0+2+Math.round(i*step*2)/2,Math.round((r*.2+i*r*.025)*2)/2];
  moving(r>12?'blades_lp':'blades_hp',{kind:'scroll',axis:'y',distance:1.5,cycles:r>12?6:8},()=>{for(let i=0;i<n;i++){const [x,h]=stage(i);for(let y=cy-h;y<cy+h-.9;y+=1.5)c('Blade tip','edge',[x,y,fz+.5],[x+1,y+1,fz+1.5]);}});
 }
 });
 // Double reduction gearbox and great gear case; one brass band wraps each level of the box
 c('Gearbox','dark',[146,4,14],[175,66,70]);skin({north:'gunmetal_plate',south:'gunmetal_plate'});c('Gearbox lid','iron',[145.5,65,13.5],[175.5,67,70.5]);
 for(const y of [14,40])c('Gearbox band','brass',[145.5,y,13.5],[175.5,y+1.5,70.5]);
 octZc('Gear case','iron',161,34,13.5,70,72.5);octZc('Gear case rim','brass',161,34,14,70,71);octZc('Gear face','dark',161,34,11,72,73);
 // 16 teeth at 22.5 degree steps, each turned to face out, so the half turn per loop is seamless
 moving('gear',{kind:'spin',axis:'z',pivot:[161,34,0],speed:.5},()=>{for(let i=0;i<16;i++){const a=i*Math.PI/8,px=161+Math.cos(a)*10.5,py=34+Math.sin(a)*10.5,ang=((i*22.5+45)%90)-45;
   c('Gear tooth','brass',[px-1,py-1,73],[px+1,py+1,74],ang?[0,0,ang]:undefined,ang?[px,py,73.5]:undefined);}
  octZc('Gear hub','brass',161,34,3.5,73,75);c('Hub cap','edge',[160,33,75],[162,35,76]);
  c('Gear spoke','iron',[152,33.5,73],[170,34.5,74]);c('Gear spoke','iron',[160.5,25,73],[161.5,43,74]);for(const a of [45,-45])c('Gear spoke','iron',[152,33.5,73],[170,34.5,74],[0,0,a],[161,34,73.5]);});
 octZc('Pinion case','brass',153,56,6,70,72.5);
 moving('pinion_1',{kind:'spin',axis:'z',pivot:[153,56,0],speed:-1.5},()=>{octZc('Pinion hub','brass',153,56,2,72.5,74);c('Pinion spoke','brass',[148.5,55.5,72.5],[157.5,56.5,73.5]);c('Pinion spoke','brass',[152.5,51.5,72.5],[153.5,60.5,73.5]);});
 octZc('Pinion case','brass',169,56,5,70,72.5);
 moving('pinion_2',{kind:'spin',axis:'z',pivot:[169,56,0],speed:-1.5},()=>{octZc('Pinion hub','brass',169,56,2,72.5,74);c('Pinion spoke','brass',[165.5,55.5,72.5],[172.5,56.5,73.5]);c('Pinion spoke','brass',[168.5,52.5,72.5],[169.5,59.5,73.5]);});
 c('Oil sight cup','brass',[171,8,70],[174,13,72]);c('Cup glass','amber',[171.5,8.5,71.5],[173.5,12,72.5]);
 c('Gearbox access plate','iron',[151,18,13],[169,46,14]);skin({north:'iron_rivets'});
 c('Breather','brass',[170,67,18],[173,71,21]);c('Breather cap','edge',[169.5,71,17.5],[173.5,72,21.5]);
 // Lagged steam lines from the boiler crowns to the HP steam chest, crossover HP to LP
 laggedPipeC('Boiler steam lead',[35,82,46],[39,88,50]);laggedPipeC('Boiler steam lead',[63,82,46],[67,88,50]);
 laggedPipeC('Steam main',[35,88,46],[84,92,50],7);laggedPipeC('Steam drop',[80,36,46],[84,88,50],7);
 for(const x of [34.5,62.5])c('Lead elbow','brass',[x,87.5,45.5],[x+5,92.5,50.5]);c('Main elbow','brass',[79.5,87.5,45.5],[84.5,92.5,50.5]);
 handwheelC(48,92,48,3);handwheelC(72,92,48,3);
 laggedPipeC('Crossover rise',[100,39,34],[104,54,38]);laggedPipeC('Crossover',[100,54,34],[118,58,38]);laggedPipeC('Crossover drop',[114,47,34],[118,58,38]);
 c('Crossover elbow','brass',[99.5,53.5,33.5],[104.5,58.5,38.5]);c('Crossover elbow','brass',[113.5,53.5,33.5],[118.5,58.5,38.5]);
 emit('pipe_joint_1','steam',[82,92.5,48],[0,1,0],.05);emit('pipe_joint_2','steam',[102,58.5,36],[0,1,0],.05);emit('pipe_joint_3','steam',[116,58.5,36],[0,1,0],.05);
 // Twin exhaust trunks rising from the gearbox and turning north to flanged outlets
 for(const tx of [148,162]){c('Exhaust trunk riser','iron',[tx,67,24],[tx+12,84,36]);skin({east:'iron_rivets',west:'iron_rivets',south:'iron_rivets'});
  c('Exhaust trunk bend','iron',[tx,72,2],[tx+12,84,36]);skin({east:'iron_rivets',west:'iron_rivets',up:'iron_rivets'});
  for(const y of [72,78])c('Trunk rib','dark',[tx-.5,y,35.5],[tx+12.5,y+1.5,36.5]);for(const z of [10,20])c('Trunk rib','dark',[tx-.5,71.5,z],[tx+12.5,84.5,z+1.5]);
  role('outlet',()=>{c('Outlet flange','edge',[tx-1.5,83,0],[tx+13.5,86,1.5]);c('Outlet flange','edge',[tx-1.5,70,0],[tx+13.5,73,1.5]);c('Outlet flange','edge',[tx-1.5,73,0],[tx+1,83,1.5]);c('Outlet flange','edge',[tx+11,73,0],[tx+13.5,83,1.5]);
  c('Outlet bore','dark',[tx+1,73,1],[tx+11,83,2]);});}
 // Feed pump on the north side
 c('Feed pump body','teal',[90,4,8],[104,16,18]);c('Feed pump cap','brass',[89.5,16,7.5],[104.5,17,18.5]);octYc('Pump air vessel','iron',97,13,3,17,26);octYc('Air vessel cap','brass',97,13,3.5,25,26.5);
 octXc('Feed line','brass',10,13,1.5,78,90);c('Pump gauge','brass',[100,17,11],[102,20,13]);
 // Raised catwalk in front of the turbines, with stairs, control stand and telegraph
 c('Catwalk deck','iron',[86,20,64],[144,22,77]);skin({up:'iron_tread'});
 c('Catwalk fascia','teal',[86,18,76.5],[144,20,77.5]);for(const x of [88,105,122,140])for(const z of [65,75]){c('Catwalk post','teal',[x,4,z],[x+2.5,18,z+2.5]);c('Post foot','dark',[x-.5,4,z-.5],[x+3,5.5,z+3]);}
 for(let i=0;i<5;i++){c('Stair tread','iron',[78+i*1.5,4+i*3.5,65],[82+i*1.5,8+i*3.5,77]);skin({up:'iron_tread'});}c('Stair stringer','teal',[77,4,77],[87,22,78]);
 railingC(86,142,77,22,12,14);railingC(86,144,64.5,22,12,58);
 for(const z of [65,77])c('Stair hand rail','brass',[78,16,z-.5],[87,17,z+.5],[0,0,22.5],[82.5,16.5,z]);
 c('Control stand','dark',[118,22,66],[132,40,70]);c('Control stand face','iron',[118.5,24,69.5],[131.5,39,70.5]);c('Stand hood','brass',[117.5,40,65.5],[132.5,41,71]);
 gaugeC(125,35,70.5);for(const x of [119.5,130.5])c('Stand lamp','amber',[x-1,32,70.5],[x+1,33.5,71.5]);
 for(const x of [121.5,128.5]){c('Control lever','iron',[x-.5,26,70.5],[x+.5,30,72]);c('Lever knob','leather',[x-1,29,71],[x+1,30.5,72.5]);}
 telegraphC(110,22,71);
 // Fire extinguishing sand bucket and oil can on the floor
 octYc('Sand bucket','leather',95,52,2.5,4,9);c('Bucket rim','brass',[92.5,8.5,49.5],[97.5,9.5,54.5]);c('Oil can','iron',[98.5,4,56.5],[101.5,8,59.5]);c('Oil can top','brass',[99,8,57],[101,9,59]);
});


// Chunky aether helpers. snapC rounds to the 0.5 px grid; boxXC stands in for an octagon too small to read as one.
const snapC=v=>Math.round(v*2)/2;
function boxXC(name,mat,y,z,r,x0,x1){c(name,mat,[x0,y-r,z-r],[x1,y+r,z+r]);}
// Octagonal ring round an x or z axis: four flat pieces and four 45° diagonals, t thick.
function ringXC(name,mat,y,z,r,t,x0,x1){const k=kOf(r),d=(r-t/2)/Math.SQRT2;c(name,mat,[x0,y+r-t,z-k],[x1,y+r,z+k]);c(name,mat,[x0,y-r,z-k],[x1,y-r+t,z+k]);c(name,mat,[x0,y-k,z+r-t],[x1,y+k,z+r]);c(name,mat,[x0,y-k,z-r],[x1,y+k,z-r+t]);
 for(const sy of [-1,1])for(const sz of [-1,1]){const cy=y+sy*d,cz=z+sz*d;c(name,mat,[x0,cy-t/2,cz-k-.5],[x1,cy+t/2,cz+k+.5],[sy*sz>0?45:-45,0,0],[(x0+x1)/2,cy,cz]);}}
function ringZC(name,mat,x,y,r,t,z0,z1){const k=kOf(r),d=(r-t/2)/Math.SQRT2;c(name,mat,[x-k,y+r-t,z0],[x+k,y+r,z1]);c(name,mat,[x-k,y-r,z0],[x+k,y-r+t,z1]);c(name,mat,[x+r-t,y-k,z0],[x+r,y+k,z1]);c(name,mat,[x-r,y-k,z0],[x-r+t,y+k,z1]);
 for(const sx of [-1,1])for(const sy of [-1,1]){const cx=x+sx*d,cy=y+sy*d;c(name,mat,[cx-k-.5,cy-t/2,z0],[cx+k+.5,cy+t/2,z1],[0,0,sx*sy>0?-45:45],[cx,cy,(z0+z1)/2]);}}
// Aether crystal cartridge lying along x: brass base cap and driving bands, violet body, stepped point and a glowing tip.
// Magazine cartridges are plain; the full version adds two driving bands, a stepped point and glow seams on all four faces, so the loaded cartridge looks the same after every quarter turn.
function cartridgeC(x0,x1,y,z,r,full){const L=x1-x0,bodyEnd=snapC(x1-r*.9),tip=snapC(x1-r*.3),rb=snapC(r+.5);
 octXc('Cartridge base cap','brass',y,z,rb,x0,x0+2);const rBoss=snapC(r*.4);rBoss>2?octXc('Base cap boss','edge',y,z,rBoss,x0-1,x0):boxXC('Base cap boss','edge',y,z,rBoss,x0-1,x0);
 octXc('Crystal cartridge','violet',y,z,r,x0+2,bodyEnd);
 const bands=(full?[.28,.62]:[]).map(f=>snapC(x0+L*f));for(const b of bands)octXc('Driving band','brass',y,z,rb,b,b+2);
 if(full){const mid=snapC(r*.78);octXc('Cartridge point','violet',y,z,mid,bodyEnd,bodyEnd+3);octXc('Cartridge point','violet',y,z,snapC(r*.55),bodyEnd+3,tip);}
 else octXc('Cartridge point','violet',y,z,snapC(r*.6),bodyEnd,tip);
 const rt=snapC(r*.28);rt>2?octXc('Cartridge tip','glow',y,z,rt,tip,x1):boxXC('Cartridge tip','glow',y,z,rt,tip,x1);
 if(!full)return;
 const spans=[[x0+3,bands[0]-.5],[bands[0]+2.5,bands[1]-.5],[bands[1]+2.5,bodyEnd-1]].filter(([a,b])=>b-a>=2);
 for(const [a,b] of spans)for(const sg of [-1,1]){c('Inner glow seam','glow',[a,y+sg*r-.5,z-.5],[b,y+sg*r+.5,z+.5]);c('Inner glow seam','glow',[a,y-.5,z+sg*r-.5],[b,y+.5,z+sg*r+.5]);}}

// III · Aether drive, large: a 9 × 7 × 8 breech-loaded resonance barrel, warship style. The armoured barrel lies along the room with its open breech at the west end, a magazine of crystal cartridges and a hoist in front of the breech, and a catwalk along the working face; conduits leave the muzzle end for the outlet on the north face.
build('engine_aether_large',()=>{
 const Y=54,Z=54,R=26,k=kOf(R);
 // Floor, with tread plate and grating painted on
 c('Cast bedplate','dark',[0,0,2],[144,3,110]);c('Bedplate brass lip','brass',[0,2,109.5],[144,3,110.5]);c('Bedplate top plate','iron',[1,3,3],[143,4,109]);skin({up:'iron_tread'});
 for(const x0 of [6,26])for(const z0 of [20,40]){c('Floor grating','dark',[x0,4,z0],[x0+14,5,z0+14]);skin({up:'gunmetal_grille'});}
 // Barrel saddles
 for(const sx of [56,100]){c('Barrel saddle','dark',[sx,4,Z-24],[sx+14,Y-14,Z+24]);
  c('Saddle cheek','iron',[sx-1,4,Z+20],[sx+15,Y-18,Z+25]);skin({south:'iron_rivets',east:'iron_rivets',west:'iron_rivets'});c('Saddle cheek','iron',[sx-1,4,Z-25],[sx+15,Y-18,Z-20]);skin({north:'iron_rivets',east:'iron_rivets',west:'iron_rivets'});
  c('Saddle trim','brass',[sx-1.5,Y-19,Z+24.5],[sx+15.5,Y-17.5,Z+25.5]);c('Saddle foot','dark',[sx-3,4,Z-28],[sx+17,8,Z+28]);
  for(const x of [sx+2,sx+12])for(const z of [Z-26,Z+26])c('Foot bolt','edge',[x-1,8,z-1],[x+1,9.5,z+1]);
  for(const z of [Z-25,Z+25])c('Trunnion cap','brass',[sx+4,Y-26,z<Z?z-1:z],[sx+10,Y-20,z<Z?z:z+1]);
  gaugeC(sx+7,18,Z+25);}
 // The armoured barrel: gunmetal plating on the long faces, brass bands
 octXc('Resonance barrel','dark',Y,Z,R,42,128);for(const q of p.slice(-6,-4))q.faces={north:'gunmetal_plate',south:'gunmetal_plate',up:'gunmetal_plate',down:'gunmetal_plate'};
 // The resonator rings and cooling fins make the working cells
 role('working',()=>{for(const x of [42,66,92,116])ringXC('Barrel band','brass',Y,Z,R+1,3,x,x+4);ringXC('Muzzle band','brass',Y,Z,R+1,3,124,128);
 for(const x of [121,123])ringXC('Cooling fin','iron',Y,Z,R+2,2,x,x+1);});
 // Glow slots: two on each flank and one on top per barrel segment, glow recessed between iron frame bars
 for(const [x0,x1] of [[47,64],[71,90],[97,114]]){
  for(const dy of [-6,4])for(const s of [-1,1]){const zf=s>0?Z+R:Z-R-1,zg=s>0?Z+R:Z-R-.5;
   c('Glow slot frame','iron',[x0-1,Y+dy-1,zf],[x1+1,Y+dy,zf+1]);c('Glow slot frame','iron',[x0-1,Y+dy+3,zf],[x1+1,Y+dy+4,zf+1]);
   c('Glow slot','glow',[x0-1,Y+dy,zg],[x1+1,Y+dy+3,zg+.5]);inset();}
  c('Top glow slot frame','iron',[x0-1,Y+R,Z-2.5],[x1+1,Y+R+1,Z-1.5]);c('Top glow slot frame','iron',[x0-1,Y+R,Z+1.5],[x1+1,Y+R+1,Z+2.5]);
  c('Top glow slot','glow',[x0-1,Y+R,Z-1.5],[x1+1,Y+R+.5,Z+1.5]);inset();
  const n=x0<60?1:x0<95?2:3,xm=(x0+x1)/2;emit('slot_'+n+'_south','mote',[xm,Y+5.5,Z+R+.5],[0,0,1],.03);emit('slot_'+n+'_north','mote',[xm,Y+5.5,Z-R-1],[0,0,-1],.03);emit('slot_'+n+'_top','mote',[xm,Y+R+.5,Z],[0,1,0],.03);}
 c('Barrel inspection hatch','iron',[74,Y+R,Z-12],[86,Y+R+1,Z-4]);c('Hatch handle','edge',[78,Y+R+1,Z-9],[82,Y+R+2,Z-7]);
 // Muzzle end and conduit manifold
 octXc('Muzzle cone','iron',Y,Z,20,128,133);octXc('Muzzle cap','dark',Y,Z,14,133,137);octXc('Muzzle glow','glow',Y,Z,8,137,138);ringXC('Muzzle cap rim','brass',Y,Z,14.5,2,133,135);
 emit('muzzle','mote',[139.5,Y,Z],[1,0,0],.15);
 moving('muzzle_rotor',{kind:'spin',axis:'x',pivot:[0,Y,Z],speed:1},()=>{c('Rotor vane','brass',[138,Y-7.5,Z-1],[139,Y+7.5,Z+1]);c('Rotor vane','brass',[138,Y-1,Z-7.5],[139,Y+1,Z+7.5]);octXc('Rotor hub','edge',Y,Z,2,138,139.5);});
 for(const dy of [-8,8]){c('Muzzle conduit','glow',[136,Y+dy-2.5,Z-2.5],[141,Y+dy+2.5,Z+2.5]);c('Conduit elbow','brass',[138,Y+dy-3,Z-3],[142,Y+dy+3,Z+3]);
  c('Conduit run north','glow',[138.5,Y+dy-2.5,2],[141.5,Y+dy+2.5,Z-2.5]);for(const z of [8,16,32,40])c('Conduit coupling','brass',[138,Y+dy-3,z],[142,Y+dy+3,z+2]);
  c('Conduit valve','brass',[137,Y+dy-3.5,24],[143,Y+dy+3.5,28]);handwheelC(140,Y+dy+3.5,26,2);}
 for(const z of [14,34])c('Conduit bracket','iron',[136,Y-12,z],[143,Y+12,z+2]);
 role('outlet',()=>{c('Outlet flange','brass',[130,Y-18,0],[144,Y+18,1.5]);for(const dy of [-8,8])octZc('Outlet bore','glow',140,Y+dy,3.5,0,1);});
 // Breech ring and the open breech
 ringXC('Breech ring','brass',Y,Z,R+3,7,35,42);ringXC('Breech ring edge','edge',Y,Z,R+3.5,1.5,35,36.5);octXc('Breech bore shadow','dark',Y,Z,R-4,41,42);
 // Motes drawn into the open breech
 emit('breech','draw',[35,Y,Z],[-1,0,0],.2);
 for(const dy of [-1,1])c('Breech warning lamp','violet',[36.5,Y+dy*8-1.5,Z+R+2.5],[40.5,Y+dy*8+1.5,Z+R+4.5]);
 // Breech door swung open to the north on a massive hinge, leaving the cartridge in plain view from the working face
 const dz0=Z-R-11,dz1=Z-R-4;
 c('Breech hinge pin','iron',[33,Y-24,Z-R-8],[38,Y+24,Z-R-3]);for(const dy of [-18,0,18])c('Hinge knuckle','brass',[32,Y+dy-3,Z-R-9],[39,Y+dy+3,Z-R-2]);
 c('Breech door','iron',[14,Y-20,dz0],[35,Y+20,dz1]);skin({north:'iron_rivets',south:'iron_rivets'});c('Door armour face','dark',[16,Y-18,dz1],[33,Y+18,dz1+1]);c('Door outer face','dark',[16,Y-18,dz0-1],[33,Y+18,dz0]);
 for(let dy=-14;dy<=14;dy+=7)c('Door locking lug','brass',[12,Y+dy-1.5,dz0+1],[15,Y+dy+1.5,dz1-1]);
 c('Door handwheel hub','edge',[22,Y-2,dz0-2],[26,Y+2,dz0-1]);ringZC('Door handwheel','brass',24,Y,6,1,dz0-2.5,dz0-1.5);
 c('Door spoke','brass',[18.5,Y-.5,dz0-2.5],[29.5,Y+.5,dz0-1.5]);c('Door spoke','brass',[23.5,Y-5.5,dz0-2.5],[24.5,Y+5.5,dz0-1.5]);
 // Crystal cartridge being loaded on its tray
 moving('cartridge',{kind:'spin',axis:'x',pivot:[0,Y,Z],speed:.25},()=>cartridgeC(14,48,Y,Z,13,true));
 c('Loading tray','brass',[10,Y-16,Z-10],[40,Y-13,Z+10]);c('Tray lip','edge',[10,Y-13,Z-10],[40,Y-11,Z-8]);c('Tray lip','edge',[10,Y-13,Z+8],[40,Y-11,Z+10]);
 for(let x=12;x<40;x+=4)c('Tray roller','iron',[x-1,Y-14,Z-9],[x+1,Y-12.5,Z+9]);
 for(const x of [14,34]){c('Tray post','iron',[x-1.5,4,Z-1.5],[x+1.5,Y-16,Z+1.5]);c('Post foot','dark',[x-3.5,4,Z-3.5],[x+3.5,6,Z+3.5]);}
 c('Rammer ram','iron',[2,Y-1.5,Z-1.5],[14,Y+1.5,Z+1.5]);c('Rammer cylinder','dark',[0,Y-4,Z-4],[6,Y+4,Z+4]);c('Rammer head','brass',[12,Y-3,Z-3],[14,Y+3,Z+3]);c('Rammer stand','dark',[0,4,Z-5],[6,Y-4,Z+5]);
 // Breech operating lever on top of the ring
 c('Breech lever pivot','brass',[36,Y+R+3,Z+8],[41,Y+R+7,Z+12]);c('Breech lever arm','iron',[37.5,Y+R+5,Z+11],[39.5,Y+R+7,Z+24]);c('Lever grip','leather',[37,Y+R+4.5,Z+22],[40,Y+R+7.5,Z+25]);
 // Magazine rack of crystal cartridges along the working face
 for(const x of [8,26,44]){c('Rack upright','iron',[x-1.5,4,86],[x+1.5,32,110]);for(const [y,z] of [[13,93],[13,104],[26,93],[26,104]])c('Cartridge cradle','brass',[x-2,y-7,z-6.5],[x+2,y-5,z+6.5]);}
 c('Rack base','dark',[4,4,86],[48,6,110]);c('Rack top rail','brass',[4,32,86],[48,33.5,88]);c('Rack top rail','brass',[4,32,108],[48,33.5,110]);c('Rack shelf','iron',[4,18,86],[48,19,88]);c('Rack shelf','iron',[4,18,108],[48,19,110]);
 for(const [y,z] of [[13,93],[13,104],[26,93],[26,104]]){cartridgeC(9,46,y,z,5.5,false);c('Slot plate','brass',[46,y-2,z-2],[47.5,y+2,z+2]);c('Slot lamp','violet',[47.5,y-1,z-1],[48.5,y+1,z+1]);}
 emit('crystal_rack','mote',[26,33.5,98],[0,1,0],.05);
 c('Magazine plate','brass',[20,7,110],[32,11,111]);skin({south:{tile:'builder_plate',uv:[0,0,12,4]}});
 for(const [x,z,s] of [[52,96,2],[55,100,1.5],[50,104,2],[53,107,1.5]])c('Crystal shard','violet',[x-s/2,4,z-s/2],[x+s/2,4+s*1.5,z+s/2],[0,22.5,0],[x,4,z]);
 // Hoist gantry over the magazine and breech
 for(const x of [2,64]){const sx=x<30?1:-1;c('Gantry post','iron',[x,4,100],[x+4,118,106]);c('Post foot','dark',[x-1,4,99],[x+5,7,107]);c('Post knee','brass',[x,108,98],[x+4,112,100]);
  c('Gantry brace','iron',[x+(sx>0?4:-10),100,101.5],[x+(sx>0?14:0),102,103.5],[0,0,-sx*45],[x+(sx>0?4:0),101,102.5]);}
 c('Gantry beam','dark',[0,114,98],[70,120,108]);skin({north:'gunmetal_plate',south:'gunmetal_plate'});c('Beam flange','brass',[0,113.5,97.5],[70,114.5,108.5]);
 c('Hoist trolley','brass',[22,110,96],[34,114,110]);c('Trolley wheel','dark',[23,112,95],[26,115,96]);c('Trolley wheel','dark',[30,112,95],[33,115,96]);
 c('Hoist drum','iron',[25,104,100],[31,110,106]);for(const x of [26,30])c('Hoist chain','dark',[x-.5,62,102.5],[x+.5,104,103.5]);
 c('Hook block','iron',[25,62,100.5],[31,66,105.5]);c('Grab yoke','brass',[22,58,100],[34,62,106]);
 for(const sx of [-1,1]){c('Grab claw','brass',[28+sx*6-1,50,101],[28+sx*6+1,58,105]);c('Claw tip','edge',[28+sx*4.5-1,48,101],[28+sx*4.5+1,51,105],[0,0,sx*22.5],[28+sx*4.5,50,103]);}
 c('Hoist motor','teal',[36,110,99],[44,116,107]);c('Motor cap','brass',[35.5,116,98.5],[44.5,117,107.5]);c('Motor end plate','dark',[44,110.5,99.5],[45,115.5,106.5]);skin({east:'gunmetal_grille'});c('Motor cable','dark',[34,113,102.5],[36,114,103.5]);
 // Catwalk along the barrel's working face, with stairs, lamps and a control stand
 c('Catwalk deck','iron',[58,22,92],[144,24,110]);skin({up:'iron_tread'});c('Catwalk fascia','teal',[58,20,109.5],[144,22,110.5]);
 for(const x of [60,84,108,140])for(const z of [93,107]){c('Catwalk post','teal',[x,4,z],[x+2.5,20,z+2.5]);c('Post foot','dark',[x-.5,4,z-.5],[x+3,5.5,z+3]);}
 for(let i=0;i<5;i++)c('Stair tread','iron',[50+i*1.5,4+i*3.5,93],[54+i*1.5,8+i*3.5,109]);c('Stair stringer','teal',[49,4,109],[59,24,110]);
 railingC(58,143,110,24,12,17);railingC(58,143,92.5,24,12,85);
 for(const x of [72,128]){c('Lamp post','brass',[x-1,24,108],[x+1,40,109.5]);c('Lamp globe','glow',[x-2,40,107],[x+2,43.5,111]);c('Lamp cap','edge',[x-2.5,43.5,106.5],[x+2.5,44.5,111]);}
 c('Toolbox','leather',[118,24,95],[126,28,99]);c('Toolbox handle','brass',[120,28,96.5],[124,29,97.5]);
 c('Control stand','dark',[96,24,94],[112,42,99]);c('Stand face','iron',[96.5,26,99],[111.5,41,100]);c('Stand hood','brass',[95.5,42,93.5],[112.5,43,100]);
 gaugeC(100,37,100);gaugeC(108,37,100);for(const x of [97.5,104,110.5])c('Stand lamp','glow',[x-1,26.5,100],[x+1,28,101]);
 for(const x of [101,107]){c('Firing lever','iron',[x-.5,28.5,100],[x+.5,32,102]);c('Lever knob','violet',[x-1,31,100.5],[x+1,32.5,102]);}
 // Charge sight tube and nameplate low on the barrel's working face
 c('Charge tube frame','brass',[44,Y-k+.5,Z+R],[64,Y-k+1.5,Z+R+1.5]);c('Charge tube frame','brass',[44,Y-k+3,Z+R],[64,Y-k+4,Z+R+1.5]);
 for(const x of [44,63])c('Charge tube end','brass',[x,Y-k+1.5,Z+R],[x+1,Y-k+3,Z+R+1.5]);
 c('Charge level','violet',[45,Y-k+1.5,Z+R],[57,Y-k+3,Z+R+1]);c('Charge tube glass','cream',[57,Y-k+1.5,Z+R],[63,Y-k+3,Z+R+1]);
 c('Barrel nameplate','brass',[98,Y-k,Z+R],[110,Y-k+4,Z+R+1]);skin({south:{tile:'builder_plate',uv:[0,0,12,4]}});
 // Lifting eyes on two bands, auxiliary conduit along the upper flank
 for(const x of [68,94]){c('Lifting eye base','brass',[x-2,Y+R+1,Z-2],[x+2,Y+R+2,Z+2]);for(const dx of [-2,1])c('Lifting eye side','edge',[x+dx,Y+R+2,Z-.5],[x+dx+1,Y+R+6,Z+.5]);c('Lifting eye top','edge',[x-2,Y+R+6,Z-.5],[x+2,Y+R+7,Z+.5]);}
 c('Aux conduit','glow',[46,Y+k+3,Z+R-5],[122,Y+k+5,Z+R-3],[45,0,0],[84,Y+k+4,Z+R-4]);
 for(let x=50;x<122;x+=12)c('Aux conduit clip','brass',[x,Y+k+2,Z+R-6],[x+2,Y+k+6,Z+R-2],[45,0,0],[x+1,Y+k+4,Z+R-4]);
 // Drain cocks under the barrel, recoil cylinders between the saddles (the cooling fins are drawn with the resonator)
 for(const x of [76,90])c('Barrel drain cock','brass',[x-1,Y-R-3,Z-1],[x+1,Y-R,Z+1]);
 for(const z of [Z-18,Z+18]){octXc('Recoil cylinder','iron',Y-20,z,3,70,100);c('Recoil rod','edge',[62,Y-21,z-1],[70,Y-19,z+1]);for(const x of [70,98])c('Cylinder collar','brass',[x,Y-23.5,z-3.5],[x+2,Y-16.5,z+3.5]);}
});


// Art id to the body block id each engine forms into.
const ids={engine_steam_small:'steam_engine_small',engine_steam_medium:'steam_engine_medium',engine_turbine_medium:'turbine_engine_medium',engine_turbine_large:'turbine_engine_large',engine_aether_large:'aether_engine_large'};

export default models;
export {models,rigs,emitters,ids};
