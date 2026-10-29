# Verified employer feed expansion

Verified 2026-10-28 using the public ATS board followed by its documented posting API. These are public listings, not employer partnerships. Counts vary and are not service guarantees. Only boards returning a valid inventory with India locations were added.

| Provider | Company | Official board | Posting API |
|---|---|---|---|
| greenhouse | AQR India | [india](https://job-boards.greenhouse.io/india) | [JSON](https://boards-api.greenhouse.io/v1/boards/india/jobs?content=true) |
| greenhouse | KRAFTON India | [kraftonindia](https://job-boards.greenhouse.io/kraftonindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/kraftonindia/jobs?content=true) |
| greenhouse | Sigmoid | [sigmoid](https://job-boards.greenhouse.io/sigmoid) | [JSON](https://boards-api.greenhouse.io/v1/boards/sigmoid/jobs?content=true) |
| greenhouse | TEGNA India | [tegnaindia](https://job-boards.greenhouse.io/tegnaindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/tegnaindia/jobs?content=true) |
| greenhouse | Karat | [karat](https://job-boards.greenhouse.io/karat) | [JSON](https://boards-api.greenhouse.io/v1/boards/karat/jobs?content=true) |
| greenhouse | Karya | [karya](https://job-boards.greenhouse.io/karya) | [JSON](https://boards-api.greenhouse.io/v1/boards/karya/jobs?content=true) |
| greenhouse | TechGrove by Banyan Software | [techgrovebybanyansoftware](https://job-boards.greenhouse.io/techgrovebybanyansoftware) | [JSON](https://boards-api.greenhouse.io/v1/boards/techgrovebybanyansoftware/jobs?content=true) |
| greenhouse | Guidepoint | [guidepoint](https://job-boards.greenhouse.io/guidepoint) | [JSON](https://boards-api.greenhouse.io/v1/boards/guidepoint/jobs?content=true) |
| greenhouse | Skild AI | [skildai-careers](https://job-boards.greenhouse.io/skildai-careers) | [JSON](https://boards-api.greenhouse.io/v1/boards/skildai-careers/jobs?content=true) |
| lever | Dun & Bradstreet | [dnb](https://jobs.lever.co/dnb) | [JSON](https://api.lever.co/v0/postings/dnb?mode=json) |
| lever | ION Group | [ion](https://jobs.lever.co/ion) | [JSON](https://api.lever.co/v0/postings/ion?mode=json) |
| lever | Level AI | [levelai](https://jobs.lever.co/levelai) | [JSON](https://api.lever.co/v0/postings/levelai?mode=json) |
| lever | Cprime | [cprime](https://jobs.lever.co/cprime) | [JSON](https://api.lever.co/v0/postings/cprime?mode=json) |
| lever | Paytm Payments Services | [paytmpayments](https://jobs.lever.co/paytmpayments) | [JSON](https://api.lever.co/v0/postings/paytmpayments?mode=json) |
| greenhouse | Capco | [capco](https://job-boards.greenhouse.io/capco) | [JSON](https://boards-api.greenhouse.io/v1/boards/capco/jobs?content=true) |
| greenhouse | AlphaSense India | [alphasenseindia](https://job-boards.greenhouse.io/alphasenseindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/alphasenseindia/jobs?content=true) |
| greenhouse | Verantos | [verantos](https://job-boards.greenhouse.io/verantos) | [JSON](https://boards-api.greenhouse.io/v1/boards/verantos/jobs?content=true) |
| greenhouse | Addepar | [addepar1](https://job-boards.greenhouse.io/addepar1) | [JSON](https://boards-api.greenhouse.io/v1/boards/addepar1/jobs?content=true) |
| greenhouse | Orion Innovation | [orioninnovationnaukri](https://job-boards.greenhouse.io/orioninnovationnaukri) | [JSON](https://boards-api.greenhouse.io/v1/boards/orioninnovationnaukri/jobs?content=true) |
| greenhouse | BlueConic | [blueconic](https://job-boards.greenhouse.io/blueconic) | [JSON](https://boards-api.greenhouse.io/v1/boards/blueconic/jobs?content=true) |
| greenhouse | Forma.ai India Campus | [formaaiinc3](https://job-boards.greenhouse.io/formaaiinc3) | [JSON](https://boards-api.greenhouse.io/v1/boards/formaaiinc3/jobs?content=true) |
| greenhouse | Clearwater | [clearwater](https://job-boards.greenhouse.io/clearwater) | [JSON](https://boards-api.greenhouse.io/v1/boards/clearwater/jobs?content=true) |
| greenhouse | Forma.ai | [formaaiinc](https://job-boards.greenhouse.io/formaaiinc) | [JSON](https://boards-api.greenhouse.io/v1/boards/formaaiinc/jobs?content=true) |
| greenhouse | Instawork | [instawork](https://job-boards.greenhouse.io/instawork) | [JSON](https://boards-api.greenhouse.io/v1/boards/instawork/jobs?content=true) |

Four discovered Ashby candidates (SurveyMonkey, Handshake, Weave and Human Archive) returned access errors during verification and were excluded. No access restriction was bypassed. Existing Notion/Sarvam configuration is retained. This batch brings the default registry from 13 to 37 employer boards, rather than claiming the proposed 100-company target is already achieved.

Overrides replace defaults: existing GREENHOUSE_BOARDS/LEVER_SITES values must be updated deliberately to include the new boards. A licensed aggregator remains optional and unconfigured; neither a credential nor redistribution permission has been supplied. LinkedIn/Internshala are not scraped.


## Expansion verified 2026-10-29

The current default registry contains **111 boards: 77 Greenhouse, 18 Lever and 16 Ashby**, including the original 37 and the 74 additions below. Each addition returned a valid documented public inventory and explicit India locations. Names were checked against the board metadata or page title; counts are observations, not promises. Public feeds are not partnerships or complete market coverage. The Pure Storage identifier currently reports the employer name Everpure, which is retained in its configured display name.

The machine-readable evidence is in `job-sources.registry.json`. Run `node scripts/sync-job-source-defaults.mjs` to regenerate public defaults, or `--check` to verify them without writing. CI checks consistency. Local private overrides replace defaults; the current workspace override was extended with these verified public board IDs without changing keys or other private configuration. No private API, guessed board, LinkedIn/Internshala scraper or paid feed was enabled. Empty inventories, denied APIs and boards without verified India roles were excluded.

| Provider | Employer | Official board | Posting API | India roles at check |
|---|---|---|---|---|
| greenhouse | Definitive Healthcare India | [definitivehcindia](https://job-boards.greenhouse.io/definitivehcindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/definitivehcindia/jobs?content=true) | 6 |
| greenhouse | Quince | [quince](https://job-boards.greenhouse.io/quince) | [JSON](https://boards-api.greenhouse.io/v1/boards/quince/jobs?content=true) | 19 |
| greenhouse | Enterpret | [enterpret](https://job-boards.greenhouse.io/enterpret) | [JSON](https://boards-api.greenhouse.io/v1/boards/enterpret/jobs?content=true) | 8 |
| greenhouse | Conga | [conga](https://job-boards.greenhouse.io/conga) | [JSON](https://boards-api.greenhouse.io/v1/boards/conga/jobs?content=true) | 4 |
| greenhouse | Jumio | [jumio](https://job-boards.greenhouse.io/jumio) | [JSON](https://boards-api.greenhouse.io/v1/boards/jumio/jobs?content=true) | 7 |
| greenhouse | Fictiv | [fictiv](https://job-boards.greenhouse.io/fictiv) | [JSON](https://boards-api.greenhouse.io/v1/boards/fictiv/jobs?content=true) | 32 |
| greenhouse | Toradex | [toradex](https://job-boards.greenhouse.io/toradex) | [JSON](https://boards-api.greenhouse.io/v1/boards/toradex/jobs?content=true) | 3 |
| greenhouse | Scopely | [scopely](https://job-boards.greenhouse.io/scopely) | [JSON](https://boards-api.greenhouse.io/v1/boards/scopely/jobs?content=true) | 12 |
| greenhouse | Redwood Software | [redwoodsoftware](https://job-boards.greenhouse.io/redwoodsoftware) | [JSON](https://boards-api.greenhouse.io/v1/boards/redwoodsoftware/jobs?content=true) | 15 |
| greenhouse | Everpure | [purestorage](https://job-boards.greenhouse.io/purestorage) | [JSON](https://boards-api.greenhouse.io/v1/boards/purestorage/jobs?content=true) | 66 |
| greenhouse | project44 | [project44](https://job-boards.greenhouse.io/project44) | [JSON](https://boards-api.greenhouse.io/v1/boards/project44/jobs?content=true) | 10 |
| greenhouse | Twilio | [twilio](https://job-boards.greenhouse.io/twilio) | [JSON](https://boards-api.greenhouse.io/v1/boards/twilio/jobs?content=true) | 8 |
| greenhouse | Zscaler | [zscaler](https://job-boards.greenhouse.io/zscaler) | [JSON](https://boards-api.greenhouse.io/v1/boards/zscaler/jobs?content=true) | 72 |
| ashby | Lambda | [Lambda](https://jobs.ashbyhq.com/Lambda) | [JSON](https://api.ashbyhq.com/posting-api/job-board/Lambda?includeCompensation=true) | 1 |
| ashby | FinAgra | [finagra](https://jobs.ashbyhq.com/finagra) | [JSON](https://api.ashbyhq.com/posting-api/job-board/finagra?includeCompensation=true) | 4 |
| ashby | emagine | [emagine](https://jobs.ashbyhq.com/emagine) | [JSON](https://api.ashbyhq.com/posting-api/job-board/emagine?includeCompensation=true) | 2 |
| ashby | Ciroos | [ciroos](https://jobs.ashbyhq.com/ciroos) | [JSON](https://api.ashbyhq.com/posting-api/job-board/ciroos?includeCompensation=true) | 4 |
| ashby | Granica | [granica](https://jobs.ashbyhq.com/granica) | [JSON](https://api.ashbyhq.com/posting-api/job-board/granica?includeCompensation=true) | 1 |
| ashby | Tilt Finance | [tilthq](https://jobs.ashbyhq.com/tilthq) | [JSON](https://api.ashbyhq.com/posting-api/job-board/tilthq?includeCompensation=true) | 3 |
| lever | Zeta | [zeta](https://jobs.lever.co/zeta) | [JSON](https://api.lever.co/v0/postings/zeta?mode=json) | 26 |
| ashby | Axelera AI | [axelera](https://jobs.ashbyhq.com/axelera) | [JSON](https://api.ashbyhq.com/posting-api/job-board/axelera?includeCompensation=true) | 1 |
| ashby | Deepgram | [deepgram](https://jobs.ashbyhq.com/deepgram) | [JSON](https://api.ashbyhq.com/posting-api/job-board/deepgram?includeCompensation=true) | 2 |
| greenhouse | Cohere Health | [coherehealth](https://job-boards.greenhouse.io/coherehealth) | [JSON](https://boards-api.greenhouse.io/v1/boards/coherehealth/jobs?content=true) | 38 |
| greenhouse | Point72 | [point72](https://job-boards.greenhouse.io/point72) | [JSON](https://boards-api.greenhouse.io/v1/boards/point72/jobs?content=true) | 41 |
| greenhouse | Commvault | [commvault](https://job-boards.greenhouse.io/commvault) | [JSON](https://boards-api.greenhouse.io/v1/boards/commvault/jobs?content=true) | 18 |
| greenhouse | Nexla | [nexla](https://job-boards.greenhouse.io/nexla) | [JSON](https://boards-api.greenhouse.io/v1/boards/nexla/jobs?content=true) | 4 |
| greenhouse | Bloomreach | [bloomreach](https://job-boards.greenhouse.io/bloomreach) | [JSON](https://boards-api.greenhouse.io/v1/boards/bloomreach/jobs?content=true) | 4 |
| greenhouse | Shubhashray Housing India | [shubhashrayhousingcareers](https://job-boards.greenhouse.io/shubhashrayhousingcareers) | [JSON](https://boards-api.greenhouse.io/v1/boards/shubhashrayhousingcareers/jobs?content=true) | 10 |
| greenhouse | DoorDash India | [doordashindia](https://job-boards.greenhouse.io/doordashindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/doordashindia/jobs?content=true) | 14 |
| greenhouse | Insurity India | [insurityindia](https://job-boards.greenhouse.io/insurityindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/insurityindia/jobs?content=true) | 56 |
| greenhouse | Sagent India | [sagentindia](https://job-boards.greenhouse.io/sagentindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/sagentindia/jobs?content=true) | 3 |
| greenhouse | Appian Corporation | [appian](https://job-boards.greenhouse.io/appian) | [JSON](https://boards-api.greenhouse.io/v1/boards/appian/jobs?content=true) | 16 |
| greenhouse | Platform Science | [platformscience](https://job-boards.greenhouse.io/platformscience) | [JSON](https://boards-api.greenhouse.io/v1/boards/platformscience/jobs?content=true) | 5 |
| greenhouse | Twin Health | [twinhealth](https://job-boards.greenhouse.io/twinhealth) | [JSON](https://boards-api.greenhouse.io/v1/boards/twinhealth/jobs?content=true) | 8 |
| greenhouse | WPP Media | [wppmedia](https://job-boards.greenhouse.io/wppmedia) | [JSON](https://boards-api.greenhouse.io/v1/boards/wppmedia/jobs?content=true) | 54 |
| greenhouse | MX Build Technologies India Private Limited | [mxbuildtechnologiesindiaprivatelimited](https://job-boards.greenhouse.io/mxbuildtechnologiesindiaprivatelimited) | [JSON](https://boards-api.greenhouse.io/v1/boards/mxbuildtechnologiesindiaprivatelimited/jobs?content=true) | 3 |
| greenhouse | Mitsogo Inc | [mitsogoinc](https://job-boards.greenhouse.io/mitsogoinc) | [JSON](https://boards-api.greenhouse.io/v1/boards/mitsogoinc/jobs?content=true) | 23 |
| greenhouse | FourKites | [fourkites](https://job-boards.greenhouse.io/fourkites) | [JSON](https://boards-api.greenhouse.io/v1/boards/fourkites/jobs?content=true) | 8 |
| greenhouse | MFSG Technologies (India) Private Limited | [mfsgtechnologiesindia](https://job-boards.greenhouse.io/mfsgtechnologiesindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/mfsgtechnologiesindia/jobs?content=true) | 5 |
| greenhouse | DevRev | [devrev](https://job-boards.greenhouse.io/devrev) | [JSON](https://boards-api.greenhouse.io/v1/boards/devrev/jobs?content=true) | 16 |
| greenhouse | NK Securities Research | [nksecuritiesresearch](https://job-boards.greenhouse.io/nksecuritiesresearch) | [JSON](https://boards-api.greenhouse.io/v1/boards/nksecuritiesresearch/jobs?content=true) | 11 |
| greenhouse | Zinnia | [zinnia](https://job-boards.greenhouse.io/zinnia) | [JSON](https://boards-api.greenhouse.io/v1/boards/zinnia/jobs?content=true) | 12 |
| greenhouse | Sureify | [sureify](https://job-boards.greenhouse.io/sureify) | [JSON](https://boards-api.greenhouse.io/v1/boards/sureify/jobs?content=true) | 5 |
| greenhouse | PayPay India | [pay2dc](https://job-boards.greenhouse.io/pay2dc) | [JSON](https://boards-api.greenhouse.io/v1/boards/pay2dc/jobs?content=true) | 11 |
| greenhouse | Graviton Research Capital LLP | [gravitonresearchcapital](https://job-boards.greenhouse.io/gravitonresearchcapital) | [JSON](https://boards-api.greenhouse.io/v1/boards/gravitonresearchcapital/jobs?content=true) | 13 |
| greenhouse | Simpplr | [Simpplr](https://job-boards.greenhouse.io/Simpplr) | [JSON](https://boards-api.greenhouse.io/v1/boards/Simpplr/jobs?content=true) | 5 |
| greenhouse | Anaplan | [anaplan](https://job-boards.greenhouse.io/anaplan) | [JSON](https://boards-api.greenhouse.io/v1/boards/anaplan/jobs?content=true) | 58 |
| greenhouse | AiDASH Inc. | [aidashinc](https://job-boards.greenhouse.io/aidashinc) | [JSON](https://boards-api.greenhouse.io/v1/boards/aidashinc/jobs?content=true) | 10 |
| greenhouse | Sumo Logic | [sumologic](https://job-boards.greenhouse.io/sumologic) | [JSON](https://boards-api.greenhouse.io/v1/boards/sumologic/jobs?content=true) | 6 |
| greenhouse | WIN Home Inspection | [winhomeinspection](https://job-boards.greenhouse.io/winhomeinspection) | [JSON](https://boards-api.greenhouse.io/v1/boards/winhomeinspection/jobs?content=true) | 17 |
| greenhouse | Atlas HXM | [atlasxhm](https://job-boards.greenhouse.io/atlasxhm) | [JSON](https://boards-api.greenhouse.io/v1/boards/atlasxhm/jobs?content=true) | 2 |
| greenhouse | VML/WPP Enterprise Solutions | [vmlenterprisesolutions](https://job-boards.greenhouse.io/vmlenterprisesolutions) | [JSON](https://boards-api.greenhouse.io/v1/boards/vmlenterprisesolutions/jobs?content=true) | 47 |
| greenhouse | Omnicom | [omccorp](https://job-boards.greenhouse.io/omccorp) | [JSON](https://boards-api.greenhouse.io/v1/boards/omccorp/jobs?content=true) | 13 |
| greenhouse | DEPT® | [dept](https://job-boards.greenhouse.io/dept) | [JSON](https://boards-api.greenhouse.io/v1/boards/dept/jobs?content=true) | 2 |
| greenhouse | WPP | [wpp](https://job-boards.greenhouse.io/wpp) | [JSON](https://boards-api.greenhouse.io/v1/boards/wpp/jobs?content=true) | 63 |
| greenhouse | Greenland Investment Management | [greenlandinvestmentmanagement](https://job-boards.greenhouse.io/greenlandinvestmentmanagement) | [JSON](https://boards-api.greenhouse.io/v1/boards/greenlandinvestmentmanagement/jobs?content=true) | 7 |
| greenhouse | Galaxy | [galaxydigitalservices](https://job-boards.greenhouse.io/galaxydigitalservices) | [JSON](https://boards-api.greenhouse.io/v1/boards/galaxydigitalservices/jobs?content=true) | 14 |
| greenhouse | Blenheim Chalcot India | [blenheimchalcotindia](https://job-boards.greenhouse.io/blenheimchalcotindia) | [JSON](https://boards-api.greenhouse.io/v1/boards/blenheimchalcotindia/jobs?content=true) | 6 |
| greenhouse | Kulfi Collective | [kulficollective](https://job-boards.greenhouse.io/kulficollective) | [JSON](https://boards-api.greenhouse.io/v1/boards/kulficollective/jobs?content=true) | 4 |
| lever | Perforce | [perforce](https://jobs.lever.co/perforce) | [JSON](https://api.lever.co/v0/postings/perforce?mode=json) | 5 |
| lever | AppZen Inc. | [appzen](https://jobs.lever.co/appzen) | [JSON](https://api.lever.co/v0/postings/appzen?mode=json) | 7 |
| lever | Entrata | [entrata](https://jobs.lever.co/entrata) | [JSON](https://api.lever.co/v0/postings/entrata?mode=json) | 3 |
| lever | Pattern | [pattern](https://jobs.lever.co/pattern) | [JSON](https://api.lever.co/v0/postings/pattern?mode=json) | 11 |
| lever | FloQast | [floqast](https://jobs.lever.co/floqast) | [JSON](https://api.lever.co/v0/postings/floqast?mode=json) | 5 |
| lever | Allata | [Allata](https://jobs.lever.co/Allata) | [JSON](https://api.lever.co/v0/postings/Allata?mode=json) | 4 |
| lever | Onit Inc. | [onit](https://jobs.lever.co/onit) | [JSON](https://api.lever.co/v0/postings/onit?mode=json) | 7 |
| lever | Smart Working Solutions | [smart-working-solutions](https://jobs.lever.co/smart-working-solutions) | [JSON](https://api.lever.co/v0/postings/smart-working-solutions?mode=json) | 6 |
| ashby | HackerOne | [hackerone](https://jobs.ashbyhq.com/hackerone) | [JSON](https://api.ashbyhq.com/posting-api/job-board/hackerone?includeCompensation=true) | 5 |
| ashby | APEXX Global | [APEXX](https://jobs.ashbyhq.com/APEXX) | [JSON](https://api.ashbyhq.com/posting-api/job-board/APEXX?includeCompensation=true) | 3 |
| lever | AHEAD | [thinkahead](https://jobs.lever.co/thinkahead) | [JSON](https://api.lever.co/v0/postings/thinkahead?mode=json) | 62 |
| ashby | Litmus | [litmus](https://jobs.ashbyhq.com/litmus) | [JSON](https://api.ashbyhq.com/posting-api/job-board/litmus?includeCompensation=true) | 10 |
| ashby | Ontic | [ontic](https://jobs.ashbyhq.com/ontic) | [JSON](https://api.ashbyhq.com/posting-api/job-board/ontic?includeCompensation=true) | 3 |
| ashby | Neural Concept | [neuralconcept](https://jobs.ashbyhq.com/neuralconcept) | [JSON](https://api.ashbyhq.com/posting-api/job-board/neuralconcept?includeCompensation=true) | 2 |
| ashby | OpenGov | [opengov](https://jobs.ashbyhq.com/opengov) | [JSON](https://api.ashbyhq.com/posting-api/job-board/opengov?includeCompensation=true) | 35 |
