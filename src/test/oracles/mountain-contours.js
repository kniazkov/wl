// Independent exact marching-squares oracle from pinned mountains.html, not the Java kernel.
// node src/test/oracles/mountain-projection.js /tmp/mountains.html /tmp/mountain
// node src/test/oracles/mountain-scree.js /tmp/mountain
// node src/test/oracles/mountain-contours.js /tmp/mountains.html /tmp/mountain
const fs=require('fs'),path=require('path'),crypto=require('crypto');
const html=fs.readFileSync(process.argv[2],'utf8'),directory=process.argv[3],w=585,h=369;
const code=html.slice(html.indexOf('function contour(a,level,dir=1)'),html.indexOf('function coat(field,level,color,alpha)'));
const contour=new Function('w','h',code+'\nreturn contour;')(w,h);
const bands=[];
for(let j=1;j<7;j++)bands.push(['shadow',j*.12,'#1b2b23',.11]);
for(let j=1;j<6;j++)bands.push(['toe',j*.15,'#716b54',.21]);
bands.push(['base',.65,'#535341',.8],['base',1,'#343942',1]);
['#43464e','#50545c','#61636a','#707276','#828080','#93908a','#a4a199','#b7b2a6','#ccc6b6','#ddd8c8','#e3dfd0']
 .forEach((c,i)=>bands.push(['a',.10+i*.085,c,1]));
const read=(m,k)=>{const b=fs.readFileSync(path.join(directory,'mode-'+m+'-'+k+'.bin'));
 return Float32Array.from({length:w*h},(_,i)=>b.readFloatLE(i*4));};
const less=(a,b)=>a[0]<b[0]||a[0]===b[0]&&a[1]<=b[1];
function digest(d){
 const segments=[];let first,last,rings=0;
 const append=(a,b)=>segments.push(less(a,b)?a+','+b:b+','+a);
 for(const m of d.matchAll(/([ML])(-?[0-9.]+) (-?[0-9.]+)|(Z)/g)){
  if(m[4]){append(last,first);rings++;continue}
  const p=[Math.round(Number(m[2])*10),Math.round(Number(m[3])*10)];
  if(m[1]==='M'){first=last=p}else{append(last,p);last=p}
 }
 segments.sort();
 return [segments.length,rings,crypto.createHash('sha256').update(segments.join('\n')).digest('hex')];
}
for(let m=0;m<6;m++){
 const arrays=Object.fromEntries(['shadow','toe','base','a'].map(k=>[k,read(m,k)]));let paths='';
 for(let i=0;i<bands.length;i++){
  const [k,level,color,alpha]=bands[i],d=contour(arrays[k],level);
  console.log([m,i,...digest(d)].join('\t'));
  if(d)paths+='<path fill-rule="evenodd" fill="'+color+'" opacity="'+alpha+'" d="'+d+'"/>';
 }
 for(const kind of ['original','adapted']){
  const fragments=fs.readFileSync(path.join(directory,'mode-'+m+'-'+kind+'-fragments.svg'),'utf8')
   .replace(/^<svg[^>]*>/,'').replace(/<\/svg>$/,'');
  fs.writeFileSync(path.join(directory,'mode-'+m+'-'+kind+'-mountains.svg'),
   '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 576 360" width="576" height="360">'+paths+fragments+'</svg>');
 }
}
