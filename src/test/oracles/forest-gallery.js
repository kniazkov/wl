// Numeric and visual oracle: execute original fixed-mode woodland shapes without changing them.
// node src/test/oracles/forest-gallery.js /tmp/forest.html /tmp/gallery
const fs=require('fs'),path=require('path'),crypto=require('crypto');
const html=fs.readFileSync(process.argv[2],'utf8'),dir=process.argv[3];
fs.mkdirSync(dir,{recursive:true});
const source=html.slice(html.indexOf('function woodland(land,mode)'),html.indexOf(" let defs='<defs><radialGradient id=\"wl-shade\""));
const woodland=new Function(source+`
 const samples=[];
 for(let k=0;k<24;k++)samples.push(k<12?oak(leaf[k%4]):spruce(fir[k%3]));
 return samples;
}
return woodland;`)();
const samples=woodland({},0);
const integer=x=>Math.round(x*100);
function segments(d) {
 const tokens=d.match(/[MLHVZmlhvz]|-?(?:\d+\.\d*|\.\d+|\d+)/g);
 let p=0,cmd='',x=0,y=0,out=[];
 const next=()=>Number(tokens[p++]);
 const point=()=>[integer(x),integer(y)];
 while(p<tokens.length){
  if(/[A-Za-z]/.test(tokens[p])){
   cmd=tokens[p++];
   if(cmd==='Z'||cmd==='z'){out.push(['Z']);continue;}
  }
  switch(cmd){
   case 'M':x=next();y=next();out.push(['M',...point()]);cmd='L';break;
   case 'L':x=next();y=next();out.push(['L',...point()]);break;
   case 'H':x=next();out.push(['L',...point()]);break;
   case 'V':y=next();out.push(['L',...point()]);break;
   case 'l':x+=next();y+=next();out.push(['L',...point()]);break;
   default:throw Error(cmd+' '+p+' '+d);
  }
 }
 return out;
}
for(let k=0;k<samples.length;k++){
 let canonical='',count=0,points=0,minX=Infinity,minY=Infinity,maxX=-Infinity,maxY=-Infinity;
 for(const match of samples[k].matchAll(/<path fill="#([0-9a-f]+)" d="([^"]*)"\/>/g)){
  count++;canonical+=match[1]+'|';
  for(const [cmd,x,y] of segments(match[2])){
   if(cmd==='Z'){canonical+='Z;';continue;}
   points++;minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);
   canonical+=cmd+':'+x+','+y+';';
  }
  canonical+='\n';
 }
 console.log([k,count,points,minX,minY,maxX,maxY,crypto.createHash('sha256').update(canonical).digest('hex')].join('\t'));
 fs.writeFileSync(path.join(dir,'tree-'+k+'.svg'),'<svg xmlns="http://www.w3.org/2000/svg" width="36" height="36" viewBox="0 0 36 36"><g transform="translate(18 30)">'+samples[k]+'</g></svg>');
}
const gallery='<svg xmlns="http://www.w3.org/2000/svg" width="288" height="108" viewBox="0 0 288 108">'+
 '<rect width="288" height="108" fill="#70a649"/>'+samples.map((sample,i)=>
  '<g transform="translate('+(i%8*36+18)+' '+(Math.floor(i/8)*36+30)+')">'+sample+'</g>').join('')+'</svg>';
fs.writeFileSync(path.join(dir,'gallery.svg'),gallery);
