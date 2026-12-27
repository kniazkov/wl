// Optional independent exact oracle through the mountain contact fields.
// git show a0bdbe2cd4eb7b3adb3743301ce07bf65a009c17:docs/prototypes/mountains.html > /tmp/mountains.html
// node src/test/oracles/mountain-projection.js /tmp/mountains.html /tmp/mountain-projection
const fs=require('fs'),path=require('path'),crypto=require('crypto');
const html=fs.readFileSync(process.argv[2],'utf8'), output=process.argv[3]||'.';
fs.mkdirSync(output,{recursive:true});
const part=(start,end)=>html.slice(html.indexOf(start),html.indexOf(end));
const relief=new Function(part('function relief(mode','function slopes(land')+'\nreturn relief;')();
const roadGeometry=new Function(part('function roadGeometry(land)','function fitRoad(land)')+'\nreturn roadGeometry;')();
let code=part('function mountainRange(land,mode)','function contour(a,level,dir=1)');
code=code.replace('function mountainRange(land,mode)','function mountainRange(land,mode,override)')
         .replace(' const groups=[',' const groups=override||[').replace(" if(mode===3)return '';","");
const arrays='const sources=new Float64Array(W*H),depths=new Float64Array(W*H),tones=new Float32Array(W*H),boost=new Uint8Array(W*H);\n'+
  'for(let row=0;row<H;row++)sources.fill(row-4,row*W,(row+1)*W);';
code=code.replace('base.fill(-50);','base.fill(-50);\n'+arrays)
         .replace('a[n+W]+=.105;val-=.19','a[n+W]+=.105;boost[n+W]=1;val-=.19')
         .replace('if(depth<12)val-=.135*(1-depth/12);',
         'if(depth<12)val-=.135*(1-depth/12);\n       sources[n]=front-4;depths[n]=depth;tones[n]=Math.min(1,Math.max(.05,val));');
code+='\nreturn {sources,depths,tones,boost,base,a,toe,shadow,fragments,W,H,groups};}';
const project=new Function(code+'\nreturn mountainRange;')();
const synthetic=[
  [[],[],[],[],[8],[],[],[],[],[]],
  [[0,1,15],[15],[],[],[],[],[],[],[],[]]
];
const digest=a=>crypto.createHash('sha256').update(Buffer.from(a.buffer,a.byteOffset,a.byteLength)).digest('hex');
for(let mode=0;mode<6;mode++){
 const land=mode<3?relief(mode,.70):{hill:()=>true};
 land.road=mode<3?roadGeometry(land):{center:()=>-1000,cells:new Set()};
 const result=project(land,mode<4?mode:0,mode>=4?synthetic[mode-4]:null);
 const road=Float64Array.from({length:result.W},(_,i)=>land.road.center(i-4));
 fs.writeFileSync(path.join(output,'mode-'+mode+'-road.bin'),Buffer.from(road.buffer));
 if(mode<3)fs.writeFileSync(path.join(output,'mode-'+mode+'-road.txt'),
   Buffer.from(road.buffer).toString('base64').match(/.{1,76}/g).join('\n')+'\n');
 for(const key of ['sources','depths','tones','boost','base','a','toe','shadow']){
  fs.writeFileSync(path.join(output,'mode-'+mode+'-'+key+'.bin'),Buffer.from(result[key].buffer));
 }
 fs.writeFileSync(path.join(output,'mode-'+mode+'-original-fragments.svg'),
   '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 576 360" width="576" height="360">'+result.fragments+'</svg>');
 console.log(JSON.stringify({mode,width:result.W,height:result.H,
  sources:digest(result.sources),depths:digest(result.depths),tones:digest(result.tones),boost:digest(result.boost),
  base:digest(result.base),a:digest(result.a),road:digest(road),toe:digest(result.toe),shadow:digest(result.shadow),
 boosted:result.boost.reduce((a,b)=>a+b,0),maxDepth:result.depths.reduce((a,b)=>Math.max(a,b),0)}));
}
