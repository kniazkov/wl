// Optional numeric oracle: executes original mountainRange() parameter generation.
// git show a0bdbe2cd4eb7b3adb3743301ce07bf65a009c17:docs/prototypes/mountains.html > /tmp/mountains.html
// node src/test/oracles/mountain-cones.js /tmp/mountains.html /tmp/mountain-cones
const fs=require('fs'),path=require('path'),crypto=require('crypto');
const html=fs.readFileSync(process.argv[2],'utf8'), output=process.argv[3]||'.';
fs.mkdirSync(output,{recursive:true});
const part=(start,end)=>html.slice(html.indexOf(start),html.indexOf(end));
const relief=new Function(part('function relief(mode','function slopes(land')+'\nreturn relief;')();
const roadGeometry=new Function(part('function roadGeometry(land)','function fitRoad(land)')+'\nreturn roadGeometry;')();
let code=part('function mountainRange(land,mode)',' const table=Float32Array');
code=code.replace("if(mode===3)return '';","if(mode===3)return {groups,parameters:[],peaks:[]};");
const start=code.indexOf(' function cone('), finish=code.indexOf(' for(let j=0;j<10;',start);
if(start<0||finish<0)throw Error('pinned cone source not found');
code=code.slice(0,start)+' const parameters=[];\n function cone(x,y,height,radius,angle){parameters.push([x-4,y-4,height,radius,angle]);}\n'+code.slice(finish);
code+='\nreturn {groups,parameters,peaks};}';
const mountainRange=new Function(code+'\nreturn mountainRange;')();
for(let mode=0;mode<4;mode++){
 const land=mode===3?{hill:()=>false}:relief(mode,.70);
 land.road=roadGeometry(land);
 const real=land.road.center, road=[];
 land.road.center=x=>{const y=real(x);road.push([x,y]);return y;};
 const {groups,parameters,peaks}=mountainRange(land,mode);
 const raw=Buffer.alloc(parameters.length*5*8), rounded=Buffer.alloc(raw.length);
 let k=0;
 for(const row of parameters)for(const value of row){
   raw.writeDoubleLE(value,k);rounded.writeBigInt64LE(BigInt(Math.round(value*1e7)),k);k+=8;
 }
 fs.writeFileSync(path.join(output,'mode-'+mode+'.bin'),raw);
 console.log(JSON.stringify({mode,groups,road,peaks:peaks.length,cones:parameters.length,
  digest:crypto.createHash('sha256').update(rounded).digest('hex')}));
}
