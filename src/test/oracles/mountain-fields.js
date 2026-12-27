// Optional independent Float32 oracle from the pinned original mountainRange().
// git show a0bdbe2cd4eb7b3adb3743301ce07bf65a009c17:docs/prototypes/mountains.html > /tmp/mountains.html
// node src/test/oracles/mountain-fields.js /tmp/mountains.html /tmp/mountain-fields
const fs=require('fs'),path=require('path'),crypto=require('crypto');
const html=fs.readFileSync(process.argv[2],'utf8'), output=process.argv[3]||'.';
fs.mkdirSync(output,{recursive:true});
const part=(start,end)=>html.slice(html.indexOf(start),html.indexOf(end));
const relief=new Function(part('function relief(mode','function slopes(land')+'\nreturn relief;')();
const roadGeometry=new Function(part('function roadGeometry(land)','function fitRoad(land)')+'\nreturn roadGeometry;')();
let code=part('function mountainRange(land,mode)',' const w=W,h=H,a=');
code=code.replace('function mountainRange(land,mode)','function mountainRange(land,mode,override)')
         .replace(' const groups=[',' const groups=override||[').replace(" if(mode===3)return '';","");
code+='\nreturn {block,z,table,W,L,groups};}';
const field=new Function(code+'\nreturn mountainRange;')();
const synthetic=[
  [[],[],[],[],[8],[],[],[],[],[]],
  [[0,1,15],[15],[],[],[],[],[],[],[],[]]
];
const digest=a=>crypto.createHash('sha256').update(Buffer.from(a.buffer,a.byteOffset,a.byteLength)).digest('hex');
for(let mode=0;mode<6;mode++){
 const land=mode<3?relief(mode,.70):{hill:()=>true};
 land.road=mode<3?roadGeometry(land):{center:()=>-1000,cells:new Set()};
 const result=field(land,mode<4?mode:0,mode>=4?synthetic[mode-4]:null);
 for(const key of ['block','z','table']){
  fs.writeFileSync(path.join(output,'mode-'+mode+'-'+key+'.bin'),Buffer.from(result[key].buffer));
 }
 console.log(JSON.stringify({mode,groups:result.groups,width:result.W,height:result.L,
  block:digest(result.block),z:digest(result.z),table:digest(result.table),max:result.z.reduce((a,b)=>Math.max(a,b),0)}));
}
