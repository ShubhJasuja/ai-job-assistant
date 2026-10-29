import {cp,mkdir} from 'node:fs/promises';
const source=new URL('../frontend/node_modules/pdfjs-dist/',import.meta.url);
const destination=new URL('../frontend/public/pdfjs/',import.meta.url);
await mkdir(destination,{recursive:true});
for(const directory of ['standard_fonts','cmaps'])await cp(new URL(directory,source),new URL(directory,destination),{recursive:true});
await mkdir(new URL('../frontend/public/licenses/',import.meta.url),{recursive:true});
await cp(new URL('LICENSE',source),new URL('../frontend/public/licenses/pdfjs-LICENSE.txt',import.meta.url));
console.log('Packaged local PDF fonts, character maps and licence.');
