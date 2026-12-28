// Independent exact Float32 oracle from the pinned original shoreline().
// git show a0bdbe2cd4eb7b3adb3743301ce07bf65a009c17:docs/prototypes/water.html > /tmp/water.html
// node src/test/oracles/water-inputs.js /tmp/water.html /tmp/water-inputs
const fs=require('fs'),path=require('path'),crypto=require('crypto');
const html=fs.readFileSync(process.argv[2],'utf8'), output=process.argv[3]||'.';
fs.mkdirSync(output,{recursive:true});
const part=(a,b)=>html.slice(html.indexOf(a),html.indexOf(b));
const charts=new Function(part('const charts=[','function terrainAt(mode,i,j)')+'\nreturn charts;')();
const flat='................';
charts.push(Array(10).fill(flat));
charts.push(Array(10).fill('~~~~~~~~~~~~~~~~'));
charts.push(['~~r...f........~','.~r..hm........~',flat,flat,'....~...........',flat,flat,flat,flat,'...............~']);
charts.push(Array.from({length:10},(_,y)=>Array.from({length:16},(_,x)=>(x+y)%2?'~':'.').join('')));
charts.push(Array.from({length:10},()=> '~~~~~~~~........'));
let seed=918273;
const random=()=>((seed=(Math.imul(seed,1664525)+1013904223)>>>0)/4294967296);
charts.push(Array.from({length:10},()=>Array.from({length:16},()=>'.~fmhr'[Math.floor(random()*6)]).join('')));
let body=part('function shoreline(land,mode)',' // Preserve islands and ponds');
body=body.replace(' function blur(a,b,n,m,step,stride,r){',' const unsmoothed=raw.slice();\n function blur(a,b,n,m,step,stride,r){');
body+='\nreturn {unsmoothed,raw,hill,stone,wood,w,h};\n}';
const shoreline=new Function('charts',part('function terrainAt(mode,i,j)','function cellsOf(mode,kind)')+
'\n'+body+'\nreturn shoreline;')(charts);
const digest=a=>crypto.createHash('sha256').update(Buffer.from(a.buffer,a.byteOffset,a.byteLength)).digest('hex');
for(let mode=0;mode<charts.length;mode++){
 const result=shoreline({},mode);
 const fields={};
 for(const name of ['unsmoothed','raw','hill','stone','wood']){
  const array=result[name];
  fs.writeFileSync(path.join(output,'mode-'+mode+'-'+name+'.bin'),Buffer.from(array.buffer));
  fields[name]=digest(array);
 }
 console.log(JSON.stringify({mode,rows:charts[mode],w:result.w,h:result.h,...fields}));
}
