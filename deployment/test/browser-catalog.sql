-- Seed only the disposable browser database. These records never come from employer feeds.
INSERT INTO jobs(title,company,location,description,source,source_job_id,employment_type,country_code,posted_date,application_url)
VALUES
    ('Backend Engineer (fixture)','Tide fixture','India','Synthetic Java backend job.','greenhouse','browser-tide','FULL_TIME','IN',CURRENT_DATE,'https://example.test/jobs/tide'),
    ('Platform Engineer (fixture)','Groww fixture','India','Synthetic engineering job.','greenhouse','browser-groww','FULL_TIME','IN',CURRENT_DATE,'https://example.test/jobs/groww'),
    ('Operations Associate (fixture)','Paytm fixture','India','Synthetic operations job.','lever','browser-paytm','FULL_TIME','IN',CURRENT_DATE,'https://example.test/jobs/paytm'),
    ('Software Intern (fixture)','Sarvam fixture','India','Synthetic internship.','ashby','browser-sarvam','INTERNSHIP','IN',CURRENT_DATE,'https://example.test/jobs/sarvam');

INSERT INTO job_source_syncs(source,status,last_attempt_at,last_success_at)
VALUES ('greenhouse','UP',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
       ('lever','UP',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
       ('ashby','UP',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
ON CONFLICT (source) DO UPDATE
SET status=EXCLUDED.status, last_attempt_at=EXCLUDED.last_attempt_at, last_success_at=EXCLUDED.last_success_at;
