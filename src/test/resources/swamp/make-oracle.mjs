// Independent extraction of the accepted source, never included in the runnable JAR.
// node make-oracle.mjs /path/to/pinned/swamp.html /path/to/test/resources/swamp
import fs from 'node:fs';
import crypto from 'node:crypto';
import zlib from 'node:zlib';
const [input, output] = process.argv.slice(2);
const source = fs.readFileSync(input, 'utf8');
const hash = data => crypto.createHash('sha256').update(data).digest('hex');
if (hash(source) !== 'e412272dfac15ff7a3dcebe2c7a2dd448beaf6852d68b7fb11742def7ad60bac') {
  throw Error('Not the pinned swamp.html');
}
const start = source.indexOf('const courses=[');
const end = source.indexOf('function costOverlay(map)');
let code = source.slice(start, end);
// Preserve all original numerical work, stop before unrelated SVG details.
const shore = 'land.shore=(x,y)=>dist[bound(Math.round(y)+4,1,h-2)*w+bound(Math.round(x)+4,1,w-2)];';
code = code.replace(shore, shore + '\n return;');
const coat = "const d=contour(field,level);return d?";
const marshStart = code.indexOf('function marshes(land,mode)');
if (marshStart < 0) throw Error('Missing marshes');
const prefix = code.slice(0,marshStart);
code = code.slice(marshStart).replace(coat, "const d=contour(field,level); bands.push({field:field===wet?'WET':field===tone?'TONE':'POOLS',level,color,alpha,d}); return d?");
const marker = "let g='';\n // Retain the grass texture through a thin cool wash.";
if (!code.includes(marker) || !code.includes("bands.push({field:")) throw Error('Source marker changed');
code = code.replace(marker, "let g='';\n const bands=[];\n // Retain the grass texture through a thin cool wash.");
const detail = "const f=x=>Math.round(x*10)/10,pt=(x,y)=>f(x)+' '+f(y);\n const index=(x,y)";
if (!code.includes(detail)) throw Error('Material boundary missing');
code = code.replace(detail, "return {wet,tone,pools,bands};\n " + detail);
const run = new Function(prefix + code + '\n return {charts,marshCells,relief,shoreline,marshes};')();
function bytes(array) {
  const b = Buffer.alloc(array.length * 4);
  array.forEach((value,i) => b.writeFloatLE(value,i*4));
  return b;
}
function doubleHex(value) {
  const b = Buffer.alloc(8); b.writeDoubleBE(value); return b.toString('hex');
}
function floatHex(value) {
  const b = Buffer.alloc(4); b.writeFloatBE(value); return b.toString('hex');
}
function segments(path) {
  const parts = [], units = [...path.matchAll(/([ML])(-?\d+(?:\.\d+)?) (-?\d+(?:\.\d+)?)|Z/g)];
  let first, last, rings=0;
  const point = (x,y) => [Math.round(Number(x)*10),Math.round(Number(y)*10)];
  const edge = (a,b) => {
    if (a[0]>b[0] || a[0]===b[0] && a[1]>b[1]) [a,b]=[b,a];
    parts.push(a.join(',')+','+b.join(','));
  };
  for (const m of units) {
    if (m[0]==='Z') { edge(last,first);rings++; }
    else if (m[1]==='M') { first=point(m[2],m[3]);last=first; }
    else { const next=point(m[2],m[3]);edge(last,next);last=next; }
  }
  parts.sort();
  return [parts.length,rings,hash(parts.join('\n'))];
}
const fields=[],contours=[],scenes=[];
for(let mode=0;mode<3;mode++){
  const land=run.relief(mode,.70);land.mode=mode;run.shoreline(land,mode);
  const w=585,h=369,shoreField=new Float32Array(w*h).fill(NaN);
  // Preserve every distance actually queried by the original material. Unused
  // samples remain NaN so the Java test detects unexpected shore queries.
  const original=land.shore;
  land.shore=(x,y)=>{
    const value=original(x,y);
    shoreField[(y+4)*w+x+4]=value;
    return value;
  };
  const {wet,tone,pools,bands}=run.marshes(land,mode);
  const packed=zlib.gzipSync(bytes(shoreField)).toString('base64');
  fs.writeFileSync(output+'/shore-'+mode+'.f32.gz.b64',packed.match(/.{1,96}/g).join('\n')+'\n');
  for(const [name,array] of [['WET',wet],['TONE',tone],['POOLS',pools]])fields.push([mode,name,hash(bytes(array)),array.filter(v=>v>0).length].join('\t'));
  if(bands.length!==15) throw Error('Wrong palette count');
  for(let i=0;i<bands.length;i++){
    const b=bands[i];
    contours.push([mode,i,b.field,doubleHex(b.level),b.color.slice(1),floatHex(b.alpha),...segments(b.d)].join('\t'));
  }
  scenes.push(mode+'\t'+run.marshCells[mode].map(cell=>cell.join(',')).join(';')+'\t'+run.charts[mode].join('/'));
  console.log('mode',mode,'wet/tone/pools',fields.slice(-3),'segments',contours.slice(-15).reduce((n,row)=>n+Number(row.split('\t')[6]),0));
}
fs.writeFileSync(output+'/fields.tsv',fields.join('\n')+'\n');
fs.writeFileSync(output+'/contours.tsv',contours.join('\n')+'\n');
fs.writeFileSync(output+'/scenes.tsv',scenes.join('\n')+'\n');
