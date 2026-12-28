// Independent brute-force world placement oracle on a fixed 64x64 map, no road.
// Prototype original spacing/edge/mixed tree/group constants; no Java bins or renderer.
// node src/test/oracles/forest-placement.js
const crypto=require('crypto'),S=64,C=36,terrain=new Uint8Array(S*S);
const cell=(x,y)=>y*S+x,put=(x,y,t=1)=>terrain[cell(x,y)]=t;
for(const [x,y] of [[2,2],[8,8],[14,14],[15,15]])put(x,y);
for(const [x,y] of [[7,8],[9,8],[8,7],[8,9]])put(x,y,4);
for(let y=20;y<=28;y++)for(let x=20;x<=28;x++)if(!(x>=23&&x<=25&&y>=23&&y<=25))put(x,y);
for(let y=20;y<=24;y++)put(0,y);
const inside=(x,y)=>x>=0&&x<S&&y>=0&&y<S,forest=(x,y)=>inside(x,y)&&terrain[cell(x,y)]===1;
const isolated=(x,y)=>!forest(x-1,y)&&!forest(x+1,y)&&!forest(x,y-1)&&!forest(x,y+1);
function basin(x,y){let count=0;for(let j=y-1;j<=y+1;j++)for(let i=x-1;i<=x+1;i++)if(inside(i,j)&&terrain[cell(i,j)]===4)count++;return count>=2;}
const wrap=x=>BigInt.asUintN(64,x),hash=(a,b)=>wrap((a^BigInt(b))*0x100000001b3n);
let fingerprint=hash(0xcbf29ce484222325n,S);for(const v of terrain)fingerprint=hash(fingerprint,v);
function rng(x,y,kind,ordinal){
 let h=hash(hash(hash(hash(fingerprint,cell(x,y)),8),kind),ordinal);
 h=wrap((h^(h>>30n))*0xbf58476d1ce4e5b9n);h=wrap((h^(h>>27n))*0x94d049bb133111ebn);h=h^(h>>31n);
 let seed=Number(BigInt.asUintN(32,h));
 return ()=>((seed=(Math.imul(seed,1664525)+1013904223)>>>0)/4294967296);
}
const open=[[0,-5,1,10],[-8,0,.96,4],[8,1,1.12,12],[14,8,.83,0],[-13,9,.83,14],[-3,8,1.12,17],[5,12,.87,1],[-8,15,.64,6],[13,14,.45,7]];
const rocks=[[1,-3,1.05,14],[-7,2,1,17],[9,3,.8,4],[-11,7,.73,6],[6,9,1.08,16],[-2,10,.85,13],[-8,12,.57,9]];
const spots=[],slots=new Int32Array(S*S);
const candidate=(x,y,scale,sample)=>({x:Math.round(x*10)/360,y:Math.round(y*10)/360,s:Math.round(scale*100)/100,sample});
function valid(p,x,y){
 if(Math.floor(p.x)!==x||Math.floor(p.y)!==y||!forest(x,y))return false;
 const dx=2.2*p.s/C,dy=.8*p.s/C;
 for(let j=Math.floor(p.y-dy);j<Math.ceil(p.y+dy);j++)for(let i=Math.floor(p.x-dx);i<Math.ceil(p.x+dx);i++)if(!forest(i,j))return false;
 return true;
}
function fits(p,sapling){
 for(const o of spots){
  const dx=p.x-o.x,dy=(p.y-o.y)*1.22,d=dx*dx+dy*dy,r=4.6/C*(p.s+o.s);
  if(d===0||!sapling&&!(o.ordinal&1)&&d<r*r)return false;
 }
 return true;
}
function putSpot(p,x,y){
 if(!valid(p,x,y)||!fits(p,false))return false;
 spots.push({...p,owner:cell(x,y),ordinal:4*slots[cell(x,y)]++});return true;
}
function trials(x,y,r,limit){
 let count=0;
 for(let t=0;t<65&&count<limit;t++){
  const px=x*C+r()*C,py=y*C+r()*C,dx=px-x*C-18,dy=py-y*C-18;
  if(!forest(x,y-1)&&dy<-8+r()*4)continue;
  if(!forest(x,y+1)&&dy>17)continue;
  if(!forest(x-1,y)&&dx<-15||!forest(x+1,y)&&dx>15)continue;
  const scale=.81+r()*.39,pine=r()<.37+.24*Math.sin(px*.043+py*.06),type=(pine?12:0)+Math.floor(r()*12);
  if(putSpot(candidate(px,py,scale,type),x,y))count++;
 }
}
for(const reserve of [true,false])for(let y=0;y<S;y++)for(let x=0;x<S;x++)if(forest(x,y)&&reserve===isolated(x,y)){
 const r=rng(x,y,0,0);
 if(!reserve){trials(x,y,r,65);continue;}
 const b=basin(x,y),shape=b?rocks:open;let count=0;
 for(const [dx,dy,s,type]of shape)if(putSpot(candidate(x*C+18+dx,y*C+18+dy,s*(b?.89:1),type),x,y))count++;
 trials(x,y,r,shape.length-count);
}
for(const p of [...spots]){
 const x=p.owner%S,y=Math.floor(p.owner/S),r=rng(x,y,2,p.ordinal);
 if(r()>=.42)continue;
 const q=candidate(p.x*C+r()*9-4,p.y*C+r()*2,.23+r()*.25,Math.floor(r()*12));
 if(valid(q,x,y)&&fits(q,true))spots.push({...q,owner:p.owner,ordinal:p.ordinal|1});
}
spots.sort((a,b)=>a.y-b.y||a.owner-b.owner||a.ordinal-b.ordinal);
const canonical=spots.map(p=>[p.owner,p.ordinal,p.sample,Math.round(p.x*360),Math.round(p.y*360),Math.round(p.s*100)].join(':')).join('\n')+'\n';
console.log([spots.length,spots.filter(p=>p.ordinal&1).length,crypto.createHash('sha256').update(canonical).digest('hex')].join('\t'));
