// Independent continuous source replay directly from the approved prototype.
// node make-tuft-oracle.mjs pinned/swamp.html output-directory
import fs from 'node:fs';
import crypto from 'node:crypto';
import zlib from 'node:zlib';
const [input,output]=process.argv.slice(2);
const source=fs.readFileSync(input,'utf8');
const hash=data=>crypto.createHash('sha256').update(data).digest('hex');
if(hash(source)!=='e412272dfac15ff7a3dcebe2c7a2dd448beaf6852d68b7fb11742def7ad60bac')throw Error('Not pinned source');
let code=source.slice(source.indexOf('const courses=['),source.indexOf('function costOverlay(map)'));
const shore='land.shore=(x,y)=>dist[bound(Math.round(y)+4,1,h-2)*w+bound(Math.round(x)+4,1,w-2)];';
code=code.replace(shore,shore+'\n return;');
code=code.replace('const stands=[];',`const stands=[];
 const boundary=seed,samples=new Float32Array(585*369).fill(NaN);
 const originalShore=land.shore;
 land.shore=(x,y)=>{const value=originalShore(x,y);samples[(Math.round(y)+4)*585+Math.round(x)+4]=value;return value;};`);
code=code.replace('stands.sort((a,b)=>a.y-b.y);','const placementSeed=seed; stands.sort((a,b)=>a.y-b.y);');
code=code.replace('return g+shadows+plants;', 'return {boundary,placementSeed,seed,stands,shadows,plants,samples,g};');
const run=new Function(code+'\nreturn {charts,marshCells,relief,shoreline,marshes};')();
function canonicalPath(d) {
  const tokens=d.match(/[MQLlZ]|-?\d+(?:\.\d+)?/g);
  const out=[];let cmd='',x=0,y=0;
  const num=()=>Math.round(Number(tokens.shift())*10);
  while(tokens.length){
    if(/[MQLlZ]/.test(tokens[0]))cmd=tokens.shift();
    if(cmd==='Z'){out.push('Z');cmd='';continue}
    if(cmd==='Q'){const a=num(),b=num();x=num();y=num();out.push('Q,'+[a,b,x,y].join(','));}
    else {const a=num(),b=num();x=cmd==='l'?x+a:a;y=cmd==='l'?y+b:b;out.push((cmd==='M'?'M':'L')+','+x+','+y);}
  }
  return out.join(';');
}
function shapes(svg) {
  return [...svg.matchAll(/<path ([^>]+)\/>/g)].map(match=>{
    const attrs=Object.fromEntries([...match[1].matchAll(/([\w-]+)="([^"]+)"/g)].map(m=>[m[1],m[2]]));
    const color=attrs.stroke??attrs.fill;
    return [color.slice(1),Math.round(Number(attrs.opacity)*100),Math.round(Number(attrs['stroke-width']??0)*10),canonicalPath(attrs.d)].join('|');
  });
}
function stand(p){return [p.x,p.y,p.s].map(v=>{const b=Buffer.alloc(8);b.writeDoubleBE(v);return b.toString('hex')}).concat(p.heads).join(',')}
const rows=[];
for(let mode=0;mode<3;mode++){
  const land=run.relief(mode,.70);land.mode=mode;run.shoreline(land,mode);
  const data=run.marshes(land,mode);
  const a=shapes(data.shadows),b=shapes(data.plants);
  rows.push([mode,data.boundary,data.placementSeed,data.seed,data.stands.length,hash(data.stands.map(stand).join('\n')),a.length,hash(a.join('\n')),b.length,hash(b.join('\n')),data.stands.reduce((n,p)=>n+p.heads,0)].join('\t'));
  fs.writeFileSync(output+'/tuft-shore-'+mode+'.f32.gz.b64',zlib.gzipSync(Buffer.from(data.samples.buffer),{level:9}).toString('base64').match(/.{1,76}/g).join('\n')+'\n');
  fs.writeFileSync(output+'/tuft-'+mode+'-pinned.svg','<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 576 360" width="576" height="360"><rect width="576" height="360" fill="#70a649"/>'+data.g+data.shadows+data.plants+'</svg>');
  console.log(rows.at(-1));
}
fs.writeFileSync(output+'/tuft.tsv',rows.join('\n')+'\n');

// Independent bounded production oracle, reading only WorldMap material/shore
// samples exported from Java. The reference code above stays unmodified.
const world=process.argv[4];
if(world){
  const shapeSource=source.slice(source.indexOf("let shadows='',plants='';",source.indexOf('const stands=[];')),source.indexOf('return g+shadows+plants;'));
  const shapeRun=new Function('stand','seed',`const stands=[stand];const rand=()=>((seed=(Math.imul(seed,1664525)+1013904223)>>>0)/4294967296);
    const f=x=>Math.round(x*10)/10,pt=(x,y)=>f(x)+' '+f(y);
    const path=(c,d,opacity=1)=>d?'<path fill="'+c+'" opacity="'+opacity+'" d="'+d+'"/>':'';
    `+shapeSource+'return {shadows,plants};');
  const metadata=fs.readFileSync(world+'/tuft-world-meta.tsv','utf8').trim().split('\n');
  const key=(group,x,y,n)=>BigInt(group)*4294967296n+BigInt(y)*262144n+BigInt(x)*16n+BigInt(n);
  const seedOf=(fingerprint,priority,phase)=>{
    const s=BigInt.asUintN(64,fingerprint^phase^(priority*0x9e3779b97f4a7c15n));
    return Number(BigInt.asUintN(32,s^(s>>32n)));
  };
  const stream=seed=>()=>((seed=(Math.imul(seed,1664525)+1013904223)>>>0)/4294967296);
  const result=[];
  for(let mode=0;mode<3;mode++){
    const [fp,tx,ty,left,top,w,h]=metadata[mode].split('\t');
    const fingerprint=BigInt('0x'+fp),column=+tx,row=+ty,x0=+left,y0=+top,width=+w,height=+h;
    const samples=fs.readFileSync(world+'/tuft-world-'+mode+'.bin');
    if(samples.length!==width*height*16)throw Error('Wrong world dimensions');
    const offset=(x,y)=>((Math.round(y)-y0)*width+Math.round(x)-x0)*16;
    const wet=(x,y)=>samples.readFloatLE(offset(x,y)),pools=(x,y)=>samples.readFloatLE(offset(x,y)+4),shore=(x,y)=>samples.readDoubleLE(offset(x,y)+8);
    const randNoise=stream(Number(BigInt.asUintN(32,fingerprint^(fingerprint>>32n)))^2893);
    const table=Float32Array.from({length:65536},()=>randNoise()*2-1);
    function noise(x,y){
      const i=Math.floor(x),j=Math.floor(y),k=(i&255)+256*(j&255);
      let a=x-i,b=y-j;a*=a*(3-2*a);b*=b*(3-2*b);
      return (1-b)*((1-a)*table[k]+a*table[(k+1)&65535])+b*((1-a)*table[(k+256)&65535]+a*table[(k+257)&65535]);
    }
    const l=column*144-40,t=row*144-40,r=(column+1)*144+41,b=(row+1)*144+41;
    const at=(x,y)=>x>1&&x<2303&&y>2&&y<2303;
    const candidates=[];
    function tuft(x,y,s,heads,priority){
      if(!at(x,y)||shore(x,y)>=0||wet(x,y)<=0||x<l||x>=r||y<t||y>=b)return;
      candidates.push({x,y,s,heads,priority});
    }
    for(let j=Math.max(0,Math.floor(t/36)-1);j<=Math.min(63,Math.floor((b-1)/36)+1);j++){
      for(let i=Math.max(0,Math.floor(l/36)-1);i<=Math.min(63,Math.floor((r-1)/36)+1);i++){
        if(chartsLocal(mode,i,j)!=='s')continue;
        const rand=stream(seedOf(fingerprint,key(0,i,j,0),0x42f119ea91c2b9d3n));
        const a=i*36,b=j*36;
        let best=-10,x0=0,y0=0;
        for(let k=0;k<30;k++){
          const x=a+6+rand()*24,y=b+11+rand()*21;
          if(!at(x,y)||shore(x,y)>-.6)continue;
          const q=wet(x,y)-.9*Math.abs(.28-pools(x,y))+rand()*.36;
          if(q>best){x0=x;y0=y;best=q}
        }
        if(best<0)continue;
        tuft(x0,y0,.78+rand()*.34,2+Math.floor(rand()*2.4),key(0,i,j,0));
        for(let k=0;k<4;k++){
          const x=x0+rand()*18-9,y=y0+rand()*10-5;
          if(wet(x,y)>.28)tuft(x,y,.52+rand()*.38,k===0?2:0,key(1,i,j,k));
        }
        for(let k=0;k<13;k++){
          const x=a+rand()*39-2,y=b+rand()*38-1;
          if(wet(x,y)<.2||pools(x,y)>.45)continue;
          const tall=rand()<(pools(x,y)>.07?.31:.13);
          tuft(x,y,tall?.65+rand()*.32:.34+rand()*.4,tall?1+Math.floor(rand()*2):0,key(2,i,j,k));
        }
      }
    }
    for(let y=Math.max(3,t|1);y<Math.min(2304,b);y+=2)for(let x=Math.max(1,l|1);x<Math.min(2304,r);x+=2){
      if(wet(x,y)<.1||noise(x/16,y/10)<-.18)continue;
      const d=shore(x,y),priority=key(3,x,y,0),rand=stream(seedOf(fingerprint,priority,0x13e7afecc7613a55n));
      if(d< -2.9||d>.55||rand()>.32)continue;
      tuft(x,y,.45+.49*rand(),rand()<.26?2:0,priority);
    }
    // Deliberately use brute-force rather than the Java spatial bucket index.
    const selected=candidates.filter(p=>!candidates.some(q=>q.priority<p.priority&&
      (p.x-q.x)**2+1.65*(p.y-q.y)**2<(p.s+q.s)**2*8))
      .filter(p=>p.x>=l+8&&p.x<r-8&&p.y>=t+8&&p.y<b-8)
      .sort((a,b)=>a.y-b.y||a.x-b.x||Number(a.priority-b.priority));
    const shadows=[],plants=[];
    for(const p of selected){
      const data=shapeRun(p,seedOf(fingerprint,p.priority,0x83484c172a9d581fn));
      shadows.push(...shapes(data.shadows));plants.push(...shapes(data.plants));
    }
    result.push([mode,selected.length,hash(selected.map(p=>stand(p)+','+p.priority).join('\n')),shadows.length,hash(shadows.join('\n')),plants.length,hash(plants.join('\n')),selected.reduce((n,p)=>n+p.heads,0)].join('\t'));
    console.log('world',mode,candidates.length,result.at(-1));
  }
  function chartsLocal(mode,x,y){return run.charts[mode]?.[y]?.[x]}
  fs.writeFileSync(output+'/tuft-world.tsv',result.join('\n')+'\n');
}
