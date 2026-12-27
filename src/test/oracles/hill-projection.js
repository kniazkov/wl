// Optional independent reference generator; source is the exact pinned hills.html.
// git show a0bdbe2cd4eb7b3adb3743301ce07bf65a009c17:docs/prototypes/hills.html > /tmp/hills-pinned.html
// node src/test/oracles/hill-projection.js /tmp/hills-pinned.html /tmp/hill-projection-oracle
const fs=require('fs'),crypto=require('crypto'),path=require('path');
const html=fs.readFileSync(process.argv[2] || 'hills-pinned.html','utf8');
const output=process.argv[3] || '.';
fs.mkdirSync(output,{recursive:true});
const reliefCode=html.slice(html.indexOf('function relief(mode'),html.indexOf('function slopes(land)'));
const originalRelief=new Function(reliefCode+'\nreturn relief;')();
const generalizedRelief=reliefCode.replace(/const rows = \[[\s\S]*?\]\[mode\];/,'const rows=mode, width=rows[0].length,height=rows.length;')
 .replaceAll('clamp(y,0,9)','clamp(y,0,height-1)').replaceAll('clamp(x,0,15)','clamp(x,0,width-1)')
 .replaceAll('length:160','length:width*height').replaceAll('j<12','j<height+2').replaceAll('i<18','i<width+2')
 .replaceAll('Math.min(9,','Math.min(height-1,').replaceAll('Math.min(15,','Math.min(width-1,')
 .replaceAll('l*16+k','l*width+k').replaceAll('clamp(Math.floor(y/36),0,9)*16+clamp(Math.floor(x/36),0,15)',
 'clamp(Math.floor(y/36),0,height-1)*width+clamp(Math.floor(x/36),0,width-1)');
const adaptedRelief=new Function(generalizedRelief+'\nreturn relief;')();
let slopes=html.slice(html.indexOf('function slopes(land)'),html.indexOf('function oldRelief(mode)'));
slopes=slopes.slice(0,slopes.indexOf('// Trace shared level curves'))+'\nreturn {w,h,a,source};\n}';
// Observation only: the original algorithm's visible source ordinate is front=y+t in array coordinates.
slopes=slopes.replace('a=new Float32Array(sz);','a=new Float32Array(sz),source=new Float64Array(sz);')
 .replace('front=y+t;last--','source[last*w+x]=y+t-4;front=y+t;last--');
if(!slopes.includes('source[last*w+x]')||!slopes.includes('gap>2'))throw Error('wrong reference');
const originalSlopes=new Function(slopes+'\nreturn slopes;')();
const generalSlopes=new Function(slopes.replace('w=585,h=369','w=land.rows[0].length*36+9,h=land.rows.length*36+9')
 .replaceAll('h+60','h+120').replaceAll('h+56','h+116')+'\nreturn slopes;')();
function crop(land,projection){
 const shade=[],source=[];let gap=0;
 for(let y=-2;y<=land.rows.length*36+2;y++)for(let x=-2;x<=land.rows[0].length*36+2;x++){
  let k=(y+4)*projection.w+x+4;
  shade.push(projection.a[k]);source.push(projection.source[k]);
  if(y<land.rows.length*36+2&&projection.source[k+projection.w]-projection.source[k]>2)gap++;
 }
 return {shade,source,gap};
}
function sha(b){return crypto.createHash('sha256').update(b).digest('hex');}
function dump(name,land,p){
 let b=Buffer.alloc(p.shade.length*12),sb=Buffer.alloc(p.shade.length*4),yb=Buffer.alloc(p.source.length*8);
 p.shade.forEach((s,i)=>{b.writeFloatLE(s,i*12);b.writeDoubleLE(p.source[i],i*12+4);sb.writeFloatLE(s,i*4);yb.writeBigInt64LE(BigInt(Math.round(p.source[i]*1e8)),i*8);});
 fs.writeFileSync(path.join(output,name+'.bin'),b);
 const guards=p.source.flatMap((value,index)=>{let q=value*1e8;return Math.abs(q-Math.floor(q)-.5)<1e-4 ? [[index,value]]:[];});
 console.log(JSON.stringify({name,size:p.shade.length,shadeDigest:sha(sb),sourceDigest:sha(yb),sourceGuards:guards,gaps:p.gap,
  min:Math.min(...p.shade.slice(0,100000)),max:Math.max(...p.shade.slice(0,100000))}));
}
for(let i=0;i<3;i++){
 let a=originalRelief(i),b=adaptedRelief(a.rows),pa=crop(a,originalSlopes(a)),pb=crop(b,generalSlopes(b));
 if(!pa.shade.every((s,j)=>Object.is(s,pb.shade[j]))||!pa.source.every((s,j)=>s===pb.source[j]))throw Error('generalization differs from reference scene '+i);
 dump('pinned-'+i,a,pa);
}
for(let [name,rows] of [['single',['.....','.....','..#..','.....','.....']],['flat',Array(6).fill('.......')],
 ['edge',['##......','#.......','.......#','.......#','.....###','.....###']]]){
 const land=adaptedRelief(rows);dump(name,land,crop(land,generalSlopes(land)));
}
