// Optional reference generator; Maven tests need only the generated SHA256 values.
// git show a0bdbe2cd4eb7b3adb3743301ce07bf65a009c17:docs/prototypes/hills.html > /tmp/hills-pinned.html
// node src/test/oracles/hill-field.js /tmp/hills-pinned.html /tmp/hill-field-oracle
// The original modern relief function is executed unmodified apart from observation of parameters.
const fs=require('fs'),crypto=require('crypto');
const path=require('path');
const html=fs.readFileSync(process.argv[2] || 'hills-pinned.html','utf8');
const output=process.argv[3] || '.';
fs.mkdirSync(output,{recursive:true});
let original=html.slice(html.indexOf('function relief(mode'),html.indexOf('function slopes(land)'));
if(!original.includes('scale===.70')||!original.includes('return Math.sqrt(z)'))throw Error('wrong prototype');
const instrument=s=>s.replace('const all=','const bumps=[];\nconst all=')
 .replace('for(let l=Math.max(0,Math.floor((cy-m)/36));','bumps.push([...item,m]);\n for(let l=Math.max(0,Math.floor((cy-m)/36));')
 .replace('return {hill,rows,elevation}','return {hill,rows,elevation,bumps,all}');
const pinned=new Function(instrument(original)+'\nreturn relief;')();
let general=original.replace(/const rows = \[[\s\S]*?\]\[mode\];/,'const rows=mode, width=rows[0].length,height=rows.length;')
 .replaceAll('clamp(y,0,9)','clamp(y,0,height-1)').replaceAll('clamp(x,0,15)','clamp(x,0,width-1)')
 .replaceAll('length:160','length:width*height').replaceAll('j<12','j<height+2').replaceAll('i<18','i<width+2')
 .replaceAll('Math.min(9,','Math.min(height-1,').replaceAll('Math.min(15,','Math.min(width-1,')
 .replaceAll('l*16+k','l*width+k').replaceAll('clamp(Math.floor(y/36),0,9)*16+clamp(Math.floor(x/36),0,15)',
 'clamp(Math.floor(y/36),0,height-1)*width+clamp(Math.floor(x/36),0,width-1)');
const adapted=new Function(instrument(general)+'\nreturn relief;')();
function digest(values){
 let b=Buffer.alloc(8*values.length);values.forEach((v,i)=>b.writeBigInt64LE(BigInt(Math.round(v*1e8)),i*8));
 return crypto.createHash('sha256').update(b).digest('hex');
}
function points(land){
 let x=[],y=[],v=[];for(let iy=0;-4.75+iy*2.875<=land.rows.length*36+4.25;iy++)
 for(let ix=0;-4.25+ix*3.125<=land.rows[0].length*36+4.75;ix++){
 const px=-4.25+ix*3.125,py=-4.75+iy*2.875;x.push(px);y.push(py);v.push(land.elevation(px,py));}
 return {x,y,v};
}
function guards(values){
 return values.flatMap((value,index)=>{
   const scaled=value*1e8;
   return Math.abs(scaled-Math.floor(scaled)-.5)<1e-4 ? [[index,value]] : [];
 });
}
function dump(name,land){
 const {x,y,v}=points(land);let b=Buffer.alloc(v.length*24);
 v.forEach((z,i)=>{b.writeDoubleLE(x[i],24*i);b.writeDoubleLE(y[i],24*i+8);b.writeDoubleLE(z,24*i+16);});
 fs.writeFileSync(path.join(output,name+'.bin'),b);
 let params=land.bumps.flat(), bp=Buffer.alloc(params.length*8);params.forEach((z,i)=>bp.writeDoubleLE(z,i*8));fs.writeFileSync(path.join(output,name+'-params.bin'),bp);
 let references=land.all.reduce((n,a)=>n+a.length,0),maxBucket=Math.max(...land.all.map(a=>a.length));
 console.log(JSON.stringify({name,rows:land.rows,heights:v.length,heightDigest:digest(v),bumpCount:land.bumps.length,paramDigest:digest(params),references,maxBucket,max:Math.max(...v),heightGuards:guards(v),parameterGuards:guards(params)}));
}
for(let i=0;i<3;i++){
 let a=pinned(i),b=adapted(a.rows);const pa=points(a),pb=points(b);
 if(JSON.stringify(pa.v)!==JSON.stringify(pb.v)||JSON.stringify(a.bumps)!==JSON.stringify(b.bumps))throw Error('adaptation differs from pinned');
 dump('pinned-'+i,a);
}
dump('single',adapted(['.....','.....','..#..','.....','.....']));
dump('flat',adapted(Array(6).fill('.......')));
dump('edge',adapted(['##......','#.......','.......#','.......#','.....###','.....###']));
dump('broad',adapted(Array(24).fill('#'.repeat(32))));
