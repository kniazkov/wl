// Independent adapted world-center oracle on exact pinned numerical contact fields.
// node src/test/oracles/mountain-projection.js /tmp/mountains.html /tmp/contact
// node src/test/oracles/mountain-scree.js /tmp/contact
const fs=require('fs'),path=require('path'),crypto=require('crypto');
const directory=process.argv[2],W=585,H=369,points=[[-1,0],[.7,.52],[1.44,.22],[-.28,-.95],
  [1,-.12],[.35,.23],[0,-.4]];
const read=(m,key)=>fs.readFileSync(path.join(directory,'mode-'+m+'-'+key+'.bin'));
function random(x,y){
  let state=Math.imul(x+287,374761393)^Math.imul(y+7,668265263)^Math.imul(10274,1274126177);
  state=Math.imul(state^(state>>>13),1274126177);state^=state>>>16;
  return ()=>{state=(Math.imul(state,1664525)+1013904223)|0;return (state>>>0)/4294967296};
}
const round=(v)=>Number(v.toFixed(1))||0;
for(let m=0;m<6;m++){
 const toes=read(m,'toe'),bases=read(m,'base'),roads=read(m,'road'),digest=crypto.createHash('sha256');
 let count=0,lightCount=0,radiusSum=0,eligible=0,paths='';
 for(let j=1;j<H-1;j++)for(let i=1;i<W-1;i++){
  const x=i-4,y=j-4,toe=toes.readFloatLE(4*(j*W+i)),base=bases.readFloatLE(4*(j*W+i));
  if(toe<=.15||base>=1.65)continue;eligible++;
  const rand=random(x,y);if(rand()>=.20*toe)continue;
  const u=rand(),r=.25+u*u*1.45,light=rand()<.55;
  const p=points.map(([dx,dy])=>[round(x+dx*r),round(y+dy*r)]);
  const box=[Math.floor(Math.min(...p.map(p=>p[0])))-4,Math.floor(Math.min(...p.map(p=>p[1])))-4,
    Math.ceil(Math.max(...p.map(p=>p[0])))+4,Math.ceil(Math.max(...p.map(p=>p[1])))+4];
  let excluded=false;
  for(let yy=box[1];yy<=box[3]&&!excluded;yy++)for(let xx=box[0];xx<=box[2];xx++){
   const road=roads.readDoubleLE(8*Math.max(0,Math.min(W-1,xx+4)));
   if(Math.abs(yy-road)<=10){excluded=true;break}
  }
  if(excluded)continue;
  // Exact row-major stream and all seven distinct polygon points.
  const b=Buffer.alloc(8+8+1+16+16*p.length);
  b.writeInt32LE(x,0);b.writeInt32LE(y,4);b.writeDoubleLE(r,8);b[16]=light?1:0;
  box.forEach((v,k)=>b.writeInt32LE(v,17+4*k));
  p.forEach(([xx,yy],k)=>{b.writeDoubleLE(xx,33+16*k);b.writeDoubleLE(yy,41+16*k)});
  digest.update(b);count++;lightCount+=light?1:0;radiusSum+=r;
  const polygon=(indices,color,alpha)=>'<path fill="'+color+'"'+(alpha?' opacity="'+alpha+'"':'')+
   ' d="M'+indices.map(i=>p[i].join(' ')).join('L')+'Z"/>';
  paths+=polygon([0,1,2,3],'#384437',.68)+polygon([0,3,4,5],light?'#8d897a':'#62655b',0)+polygon([0,3,6],'#c4bba4',0);
 }
 const original=fs.readFileSync(path.join(directory,'mode-'+m+'-original-fragments.svg'),'utf8').match(/opacity=".68"/g)||[];
 fs.writeFileSync(path.join(directory,'mode-'+m+'-adapted-fragments.svg'),
 '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 576 360" width="576" height="360">'+paths+'</svg>');
 console.log(JSON.stringify({mode:m,eligible,original:original.length,count,lightCount,radiusSum,digest:digest.digest('hex')}));
}
