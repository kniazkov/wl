// Optional independent contour oracle from exact pinned hills.html.
// git show a0bdbe2cd4eb7b3adb3743301ce07bf65a009c17:docs/prototypes/hills.html > /tmp/hills-pinned.html
// node src/test/oracles/hill-contours.js /tmp/hills-pinned.html /tmp/hill-contours-oracle
const fs=require('fs'),crypto=require('crypto'),path=require('path');
const html=fs.readFileSync(process.argv[2] || 'hills-pinned.html','utf8'), output=process.argv[3] || '.';
fs.mkdirSync(output,{recursive:true});
const reliefCode=html.slice(html.indexOf('function relief(mode'),html.indexOf('function slopes(land)'));
const relief=new Function(reliefCode+'\nreturn relief;')();
let slopes=html.slice(html.indexOf('function slopes(land)'),html.indexOf('function oldRelief(mode)'));
const originalSlopes=new Function(slopes+'\nreturn slopes;')();
// The original contour() body is executed without changes, observing each level separately.
slopes=slopes.slice(0,slopes.lastIndexOf("let result='';"))+
 '\nlet bands=[];for(let side of [-1,1])for(let j=1;j<=11;j++)bands.push({side,j,path:contour((j-.5)/14,side)});return bands;}';
const bands=new Function(slopes+'\nreturn slopes;')();
function pointOrder(a,b){return a[0]-b[0] || a[1]-b[1];}
function segment(a,b){
 if(pointOrder(a,b)>0)[a,b]=[b,a];
 return [...a,...b].join(',');
}
function inView(a){return a[0]>=0&&a[0]<=5760&&a[1]>=0&&a[1]<=3600;}
function segments(d){
 let result=[];
 for(const ring of d.split('Z')){
  const points=Array.from(ring.matchAll(/[ML](-?\d+(?:\.\d+)?) (-?\d+(?:\.\d+)?)/g),m=>[Math.round(+m[1]*10),Math.round(+m[2]*10)]);
  for(let i=0;i<points.length;i++){
   let a=points[i],b=points[(i+1)%points.length];
   if(inView(a)&&inView(b))result.push(segment(a,b));
  }
 }
 return result.sort();
}
const sha=s=>crypto.createHash('sha256').update(s).digest('hex');
for(let i=0;i<3;i++){
 const land=relief(i),levels=bands(land),records=[];
 for(const b of levels){
  const s=segments(b.path);
  records.push({side:b.side,level:b.j,segments:s.length,digest:sha(s.join('\n'))});
 }
 console.log(JSON.stringify({mode:i,levels:records}));
 fs.writeFileSync(path.join(output,'pinned-'+i+'-levels.json'),JSON.stringify(levels));
 fs.writeFileSync(path.join(output,'pinned-'+i+'-slopes.svg'),
  '<svg xmlns="http://www.w3.org/2000/svg" width="576" height="360" viewBox="0 0 576 360">'+originalSlopes(land)+'</svg>');
}
