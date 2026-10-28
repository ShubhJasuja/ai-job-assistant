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
