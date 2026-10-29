import {readFile,writeFile} from 'node:fs/promises';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const {feeds}=JSON.parse(await readFile(path.join(root,'job-sources.registry.json'),'utf8'));
const seen=new Set();
for(const feed of feeds){const key=feed.provider+':'+feed.board.toLowerCase();if(seen.has(key)||!['greenhouse','lever','ashby'].includes(feed.provider)||!feed.board.match(/^[A-Za-z0-9_-]{1,100}$/)||!feed.company||/[,=\r\n${}]/.test(feed.company))throw Error('Invalid or duplicate public feed entry.');seen.add(key);}
for(const [provider,setting,variable] of [['greenhouse','greenhouse-boards','GREENHOUSE_BOARDS'],['lever','lever-sites','LEVER_SITES'],['ashby','ashby-boards','ASHBY_BOARDS']]){
 const value=feeds.filter(feed=>feed.provider===provider).map(feed=>feed.board+'='+feed.company).join(',');
 for(const [filename,pattern,replacement] of [['src/main/resources/application.yml',new RegExp('^  '+setting+':.*$','m'),'  '+setting+': ${'+variable+':'+value+'}'],['.env.example',new RegExp('^'+variable+'=.*$','m'),variable+'='+value]]){
  const file=path.join(root,filename),source=await readFile(file,'utf8');if(!pattern.test(source))throw Error('Missing source configuration placeholder.');
  const updated=source.replace(pattern,()=>replacement);if(process.argv.includes('--check')){if(updated!==source)throw Error('Source defaults differ from the verified registry: '+filename);}else await writeFile(file,updated);
 }
}
console.log('Verified source defaults:',feeds.length,'boards.');
