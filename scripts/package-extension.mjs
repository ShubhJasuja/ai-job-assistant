import {readdir,readFile,mkdir,writeFile} from 'node:fs/promises';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const publicOrigin=process.env.PATHWISE_PUBLIC_ORIGIN?.trim();
let approvedOrigin;
if(publicOrigin){const url=new URL(publicOrigin);if(url.protocol!=='https:'||url.username||url.password||url.search||url.hash||url.pathname!=='/')throw Error('PATHWISE_PUBLIC_ORIGIN must be an exact HTTPS website origin.');approvedOrigin=url.origin;}
const table=Array.from({length:256},(_,n)=>{for(let k=0;k<8;k++)n=n&1?0xedb88320^(n>>>1):n>>>1;return n>>>0;});
const crc=bytes=>{let value=0xffffffff;for(const byte of bytes)value=table[(value^byte)&255]^(value>>>8);return (value^0xffffffff)>>>0;};
const local=[],central=[];let offset=0;
const names=(await readdir(path.join(root,'extension'),{withFileTypes:true})).filter(file=>file.isFile()&&/\.(json|js|css|html|md)$/.test(file.name)).map(file=>file.name).sort();
for(const name of names){let data=await readFile(path.join(root,'extension',name));if(name==='manifest.json'&&approvedOrigin){const manifest=JSON.parse(data);manifest.externally_connectable={matches:[approvedOrigin+'/*']};data=Buffer.from(JSON.stringify(manifest,null,2)+'\n');}const filename=Buffer.from(name),checksum=crc(data),header=Buffer.alloc(30),directory=Buffer.alloc(46);header.writeUInt32LE(0x04034b50);header.writeUInt16LE(20,4);header.writeUInt16LE(0x800,6);header.writeUInt16LE(33,12);header.writeUInt32LE(checksum,14);header.writeUInt32LE(data.length,18);header.writeUInt32LE(data.length,22);header.writeUInt16LE(filename.length,26);directory.writeUInt32LE(0x02014b50);directory.writeUInt16LE(20,4);directory.writeUInt16LE(20,6);directory.writeUInt16LE(0x800,8);directory.writeUInt16LE(33,14);directory.writeUInt32LE(checksum,16);directory.writeUInt32LE(data.length,20);directory.writeUInt32LE(data.length,24);directory.writeUInt16LE(filename.length,28);directory.writeUInt32LE(offset,42);local.push(header,filename,data);central.push(directory,filename);offset+=header.length+filename.length+data.length;}
const directories=Buffer.concat(central),end=Buffer.alloc(22);end.writeUInt32LE(0x06054b50);end.writeUInt16LE(names.length,8);end.writeUInt16LE(names.length,10);end.writeUInt32LE(directories.length,12);end.writeUInt32LE(offset,16);
const output=path.join(root,'frontend/public/downloads');await mkdir(output,{recursive:true});await writeFile(path.join(output,'pathwise-autofill.zip'),Buffer.concat([...local,directories,end]));console.log(`Packaged ${names.length} extension source files.`);
