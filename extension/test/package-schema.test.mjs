import {test} from 'node:test';
import assert from 'node:assert/strict';
import {validatePackage} from '../package.js';
const packet=()=>({schemaVersion:3,exportId:'00000000-0000-0000-0000-000000000001',profileRevision:0,resumeId:null,resumeRevision:null,payloadHash:'a'.repeat(64),destination:'https://job-boards.greenhouse.io/owned-fixture/jobs/123',employer:'Owned fixture',jobTitle:'Employer application',expiresAt:new Date(Date.now()+1800000).toISOString(),candidate:{name:'Example Candidate',email:'candidate@example.test',phone:'',details:{linkedin:'https://www.linkedin.com/in/example',portfolio:'https://example.test'}},resume:null,coverLetter:null,answers:{}});
test('contact-only packages validate without an attachment and strip credentials',async()=>{
 const result=await validatePackage({...packet(),accessToken:'must-not-leave-portal'});assert.equal(result.resume,null);assert.equal(result.resumeId,null);assert.equal(result.accessToken,undefined);assert.equal(result.candidate.details.portfolio,'https://example.test');
});
test('contact-only packages reject hidden document bytes, missing revisions and expiry',async()=>{
 for(const change of [{resume:{base64:'hidden'}},{resumeId:1},{resumeRevision:1},{coverLetter:'hidden letter'},{profileRevision:null},{expiresAt:new Date(0).toISOString()}])await assert.rejects(validatePackage({...packet(),...change}));
});
