import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {spawnSync} from 'node:child_process';
import {fileURLToPath} from 'node:url';
const root=fileURLToPath(new URL('../../',import.meta.url));
const pack=origin=>spawnSync(process.execPath,['scripts/package-extension.mjs'],{cwd:root,env:{...process.env,PATHWISE_PUBLIC_ORIGIN:origin},encoding:'utf8'});
function entries(bytes){const result=new Map();let offset=0;while(bytes.readUInt32LE(offset)===0x04034b50){const size=bytes.readUInt32LE(offset+18),nameLength=bytes.readUInt16LE(offset+26),extra=bytes.readUInt16LE(offset+28),start=offset+30+nameLength+extra;result.set(bytes.subarray(offset+30,offset+30+nameLength).toString(),bytes.subarray(start,start+size));offset=start+size;}return result;}
test('public packaging pins one origin, retains minimal permissions and has the expected stable identity',async()=>{
 const source=await readFile(new URL('../manifest.json',import.meta.url));
 try{
  assert.equal(pack('https://careers.example.test').status,0);
  const zip=entries(await readFile(new URL('../../frontend/public/downloads/pathwise-autofill.zip',import.meta.url))),manifest=JSON.parse(zip.get('manifest.json'));
  assert.deepEqual(manifest.externally_connectable,{matches:['https://careers.example.test/*']});assert.deepEqual(manifest.permissions,['activeTab','scripting']);assert.equal(manifest.host_permissions,undefined);assert.equal(zip.has('session-connection.js'),true);
  const id=[...createHash('sha256').update(Buffer.from(manifest.key,'base64')).digest().subarray(0,16)].map(byte=>String.fromCharCode(97+(byte>>4),97+(byte&15))).join('');
  assert.match(await readFile(new URL('../../frontend/src/browser-extension-id.ts',import.meta.url),'utf8'),new RegExp("'"+id+"'"));
  assert.deepEqual(await readFile(new URL('../manifest.json',import.meta.url)),source);
  for(const invalid of ['http://example.test','https://user:secret@example.test','https://example.test/path','https://example.test?key=secret','https://example.test/#fragment'])assert.notEqual(pack(invalid).status,0);
 }finally{assert.equal(pack('').status,0);}
});
