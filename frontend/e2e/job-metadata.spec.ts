import {test,expect} from './fixture-test';
import {freshness} from '../src/job-metadata';
import type {Job} from '../src/types';

const now=Date.parse('2026-10-28T00:15:00+05:30');
const base:Job={id:901,title:'Software Intern',company:'Metadata fixture',location:'Bengaluru, India',description:'An illustrative fixture for verifying source metadata.',source:'ashby',employmentType:'INTERNSHIP',applicationUrl:'https://example.com/careers',publicationBasis:'PUBLISHED',salaryDisplay:'₹20,000–₹25,000/month'};
for(const [minutes,label] of [[10,'10m ago'],[59,'59m ago'],[60,'1h ago'],[1380,'23h ago'],[1440,'1d ago'],[4320,'3d ago']] as const){test(`publication freshness correctly labels ${minutes} minutes`,()=>{expect(freshness({...base,publishedAt:new Date(now-minutes*60000).toISOString()},now).text).toBe(`Posted ${label}`);});}
test('publication precision never comes from discovery, update or source creation',()=>{
  expect(freshness({...base,postedDate:null,sourceUpdatedAt:'2026-10-27T15:00:00',ingestedAt:new Date(now).toISOString()},now).text).toMatch(/^Updated on/);
  expect(freshness({...base,sourceCreatedAt:new Date(now-3600000).toISOString(),publicationBasis:'CREATED'},now).text).toBe('Created 1h ago');
  expect(freshness({...base,postedDate:'2026-10-27',publishedAt:null,publicationBasis:'DATE'},now).text).toMatch(/^Posted on/);
  expect(freshness({...base,publishedAt:'bad',postedDate:null},now).text).toBe('Posting date not supplied');
  expect(freshness({...base,publishedAt:new Date(now+60000).toISOString()},now).text).toBe('Publication time unverified');
  expect(freshness({...base,publishedAt:'2026-10-27T18:15:00Z'},now).text).toBe('Posted 30m ago');
});

test('cards and details show actual pay and source precision on desktop and mobile',async({page})=>{
  const fixed=Date.parse('2026-10-28T00:15:00+05:30');await page.clock.install({time:fixed});
  const conditions='The quoted base salary applies only to the specified location. Employer benefits and bonus terms require review.';
  const jobs=[{...base,publishedAt:new Date(fixed-35*60000).toISOString()},{...base,id:902,title:'Finance Analyst',employmentType:'FULL_TIME',publishedAt:new Date(fixed-3*3600000).toISOString(),salaryDisplay:'₹6,00,000–₹10,00,000/year Employer note: '+conditions},{...base,id:903,title:'Design Intern',publicationBasis:'DATE',postedDate:'2026-10-27',salaryDisplay:null}];
  await page.route('**/api/v1/jobs/search*',r=>r.fulfill({json:{items:jobs,totalElements:jobs.length,hasNext:false}}));
  await page.goto('/#Discover%20jobs');const cards=page.locator('.job-card');await expect(cards).toHaveCount(3);await expect(cards.nth(0)).toContainText('Posted 35m ago');await expect(cards.nth(0)).toContainText('₹20,000–₹25,000/month');await expect(cards.nth(1)).toContainText('₹6,00,000–₹10,00,000/year');await expect(cards.nth(2)).toContainText('Stipend not disclosed');
  await page.screenshot({path:'../target/job-metadata-cards-desktop.png'});await page.getByRole('button',{name:base.title,exact:true}).click();const dialog=page.getByRole('dialog');await expect(dialog).toContainText('Posted 35m ago');await expect(dialog.locator('.job-facts')).toContainText('₹20,000–₹25,000/month');await page.screenshot({path:'../target/job-metadata-details-desktop.png'});
  await page.setViewportSize({width:390,height:844});await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);await expect(dialog.getByRole('link',{name:'Apply on employer site ↗'})).toBeVisible();await page.screenshot({path:'../target/job-metadata-details-mobile.png'});await dialog.getByRole('button',{name:'Close job details'}).click();await expect(cards.nth(0)).toContainText('₹20,000–₹25,000/month');await page.screenshot({path:'../target/job-metadata-cards-mobile.png'});
  const second=cards.nth(1);await expect(second.getByText(conditions,{exact:true})).toBeHidden();await second.getByText('Employer pay conditions',{exact:true}).click();await expect(second.getByText(conditions,{exact:true})).toBeVisible();await second.getByRole('button',{name:'Finance Analyst',exact:true}).click();await expect(dialog.locator('.job-facts')).toContainText('₹6,00,000–₹10,00,000/year');await dialog.getByText('Employer pay conditions',{exact:true}).click();await expect(dialog.getByText(conditions,{exact:true})).toBeVisible();await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
});

test.use({timezoneId:'Asia/Kolkata'});

test('UTC and India show the same elapsed freshness with different local publication tooltips',async({browser})=>{
  const titles:string[]=[];
  for(const timezoneId of ['UTC','Asia/Kolkata']){
    const context=await browser.newContext({baseURL:process.env.PLAYWRIGHT_BASE_URL||'http://127.0.0.1:5173',ignoreHTTPSErrors:process.env.PLAYWRIGHT_BASE_URL==='https://localhost:18443',timezoneId});const page=await context.newPage();
    try{await page.clock.install({time:now});await page.route('**/api/v1/jobs/search*',r=>r.fulfill({json:{items:[{...base,publishedAt:'2026-10-27T18:15:00Z'}],totalElements:1,hasNext:false}}));await page.goto('/#Discover%20jobs');await expect(page.locator('.job-freshness').first()).toHaveText('Posted 30m ago');titles.push((await page.locator('.job-freshness').first().getAttribute('title'))!);}finally{await context.close();}
  }
  expect(titles[0]).not.toBe(titles[1]);
});
