// Original JS shoreline before materials; no topology repairs, independently reproducible.
const fs=require('fs'),crypto=require('crypto');
const html=fs.readFileSync(process.argv[2],'utf8');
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
let body=part('function shoreline(land,mode)','   if(d< -23)continue;')+'\n}\nreturn {dist,w,h};\n}';
const shoreline=new Function('charts',part('function terrainAt(mode,i,j)','function cellsOf(mode,kind)')+
'\n'+body+'\nreturn shoreline;')(charts);
for(let mode=0;mode<charts.length;mode++){
 const {dist,w,h}=shoreline({},mode);
 const interior=new Float32Array((w-2)*(h-2));
 for(let y=1;y<h-1;y++)interior.set(dist.subarray(y*w+1,y*w+w-1),(y-1)*(w-2));
 console.log(mode,crypto.createHash('sha256').update(Buffer.from(interior.buffer)).digest('hex'));
}
