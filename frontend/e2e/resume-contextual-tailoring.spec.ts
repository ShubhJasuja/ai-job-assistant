import {test,expect} from './fixture-test';
import {randomUUID} from 'node:crypto';
import {mkdir,writeFile} from 'node:fs/promises';
import {textPdf} from './pdf-fixture';
import {resumeStep} from './resume-flow';

const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
const password='Contextual-Resume-Fixture1';
const lines=[
  'Example Candidate','example@example.test','Projects','MiniCache',
  '- Worked on a project where I used Java to build a TCP server handling SET, GET and TTL commands for 20 clients.',
  '- I wrote code with ConcurrentHashMap so multiple clients can read and write keys safely.',
  '- Implemented key expiration with lazy on-access checks and an active background sweeper.',
  '- Implemented graceful server shutdown and socket management.',
  '- Used JUnit to test parsing, CRUD, expiration and concurrency.',
  'Trading API',
  '- Created endpoints for user authentication and buy/sell order execution.',
  '- Used Java and SpringBoot to implement the REST layer.',
  '- Stored accounts, holdings and transaction history in MySQL tables using JDBC CRUD operations.',
  'Education','BTech Computer Engineering',
];
const jd='Backend developer\nRequirements\nDevelop Java RESTful endpoints using Spring Boot.\nBuild TCP network services with concurrent key access.\nImplement expiration behavior and automated tests with JUnit.\nWork with MySQL and JDBC for transaction history.\nPreferred\nDocker and Kubernetes.';

for(const mode of ['LOCAL','AI'] as const)test(`PDF ${mode} produces a real saved improvement with intact evidence and export`,async({page,request})=>{
  test.skip(mode==='AI'&&process.env.E2E_LIVE_AI!=='true','Explicit opt-in for a configured provider with synthetic data.');
  test.setTimeout(150000);
  const account=await request.post(api+'/auth/register',{data:{email:`contextual-resume-${randomUUID()}@example.test`,password}});
  expect(account.ok()).toBeTruthy();const token=(await account.json()).accessToken,headers={Authorization:`Bearer ${token}`};
  try{
    await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);await page.goto('/#Resumes');
    const skip=page.getByRole('button',{name:'Skip tour',exact:true});if(await skip.isVisible())await skip.click();
    await page.getByLabel('Import original resume',{exact:true}).setInputFiles({name:'Backend evidence.pdf',mimeType:'application/pdf',buffer:textPdf(lines,{fontSize:9,lineHeight:18})});
    await expect(page.getByText('Original PDF retained · 1 page',{exact:false})).toBeVisible();
    const original=(await(await request.get(api+'/resumes',{headers})).json())[0];
    await resumeStep(page,1);await page.getByLabel('Job description',{exact:true}).fill(jd);
    const choice=page.getByRole('radio',{name:mode==='AI'?/^AI tailoring/:/^Local refinement/});
    if(await choice.count())await choice.check();else await page.getByLabel('Tailoring method',{exact:true}).selectOption(mode);
    if(mode==='AI')await page.getByRole('checkbox',{name:/I agree to send my complete resume text/}).check();
    await page.getByRole('button',{name:'Create tailored draft',exact:true}).click();
    await expect(page.getByLabel('Proposed version',{exact:true})).toBeVisible({timeout:100000});
    const draft=(await(await request.get(api+'/workspace/items',{headers})).json()).find((item:{kind:string})=>item.kind==='RESUME_VERSION');
    expect(draft.content).not.toBe(original.content.replace(/\r\n?/g,'\n'));expect(draft.originalContent).toBe(original.content);
    expect(draft.content).toContain('20 clients');expect(draft.content).toContain('ConcurrentHashMap');
    expect(draft.content).not.toMatch(/Docker|Kubernetes/);expect(draft.analysis.algorithm).toBe('relevance-v5');
    expect(draft.analysis.unsupportedTerms).toEqual([]);expect(draft.analysis.missingTerms).toContain('kubernetes');
    expect(draft.content).toContain('example@example.test');expect(draft.content).toContain('BTech Computer Engineering');
    if(mode==='LOCAL')expect(draft.content).not.toContain('Worked on a project');
    else{
      const statements=draft.content.split('\n') as string[];
      const connectedApi=statements.some(line=>/REST/i.test(line)&&/Spring Boot/i.test(line)&&/(authentication|order|endpoints)/i.test(line));
      const explainedConcurrency=statements.some(line=>/ConcurrentHashMap/.test(line)&&/\b(?:concurrent|thread[- ]safe)\b/i.test(line.replace(/ConcurrentHashMap/g,'')));
      expect(connectedApi||explainedConcurrency).toBe(true);
      expect(draft.content).not.toContain('Worked on a project');
      expect(draft.content).not.toContain('I wrote code with');
      expect(draft.analysis.improvement).toBeGreaterThan(0);
    }
    expect((await(await request.get(api+'/resumes',{headers})).json())[0].content).toBe(original.content);
    await page.getByRole('button',{name:'I reviewed this version — approve',exact:true}).click();
    await expect(page.getByText('Version approved. Any later edit requires review again.',{exact:true})).toBeVisible();
    await resumeStep(page,3);await page.getByRole('button',{name:'Preview saved PDF',exact:true}).click();
    const viewer=page.getByRole('region',{name:'Validated saved resume PDF',exact:true});await expect(viewer).toHaveAttribute('data-pdf-rendered','true');
    await viewer.getByText('Read or copy page text',{exact:true}).click();
    expect((await viewer.locator('pre').textContent())!.replace(/\s/g,'')).toBe(draft.content.replace(/\s/g,''));
    await mkdir('../target/contextual-tailoring',{recursive:true});
    await writeFile(`../target/contextual-tailoring/${mode.toLowerCase()}.json`,JSON.stringify({original:original.content,tailored:draft.content,analysis:draft.analysis},null,2));
    await page.screenshot({path:`../target/contextual-tailoring/${mode.toLowerCase()}.png`,fullPage:true});
    await page.reload();expect((await(await request.get(api+'/workspace/items',{headers})).json())[0].content).toBe(draft.content);
  }finally{expect((await request.post(api+'/account/delete',{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).status()).toBe(204);}
});

test('an already aligned local resume shows an honest result without saving a duplicate',async({page,request})=>{
  const account=await request.post(api+'/auth/register',{data:{email:`contextual-unchanged-${randomUUID()}@example.test`,password}});
  expect(account.ok()).toBeTruthy();const token=(await account.json()).accessToken,headers={Authorization:`Bearer ${token}`};
  try{
    await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);await page.goto('/#Resumes');
    const skip=page.getByRole('button',{name:'Skip tour',exact:true});if(await skip.isVisible())await skip.click();
    await page.getByLabel('Import original resume',{exact:true}).setInputFiles({name:'Aligned.txt',mimeType:'text/plain',buffer:Buffer.from('- Developed Java services')});
    await expect(page.getByText('Imported and saved as an original resume. Review the extracted text before tailoring.')).toBeVisible();
    await resumeStep(page,1);await page.getByLabel('Job description',{exact:true}).fill('Requirements\nDevelop Java services.');
    const choice=page.getByRole('radio',{name:/^Local refinement/});if(await choice.count())await choice.check();else await page.getByLabel('Tailoring method',{exact:true}).selectOption('LOCAL');
    await page.getByRole('button',{name:'Create tailored draft',exact:true}).click();
    await expect(page.getByRole('alert')).toContainText('no duplicate draft was saved');
    expect(await(await request.get(api+'/workspace/items',{headers})).json()).toHaveLength(0);
    expect((await(await request.get(api+'/resumes',{headers})).json())[0].content).toBe('- Developed Java services');
  }finally{expect((await request.post(api+'/account/delete',{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).status()).toBe(204);}
});
