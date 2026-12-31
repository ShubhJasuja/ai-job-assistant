$ErrorActionPreference='Stop'
$suffix=[Guid]::NewGuid().ToString('N').Substring(0,10)
$network="pathwise-restore-$suffix"
$sourceDb="pathwise-restore-source-$suffix"
$targetDb="pathwise-restore-target-$suffix"
$backupVolume="pathwise-restore-backups-$suffix"
$keyVolume="pathwise-restore-keys-$suffix"
$env:PGPASSWORD=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:POSTGRES_PASSWORD=$env:PGPASSWORD
$created=@()
function Sql([string]$Container,[string]$Statement){
    $result=$Statement | docker exec -i $Container psql -XAt -U audit -d audit -v ON_ERROR_STOP=1
    if($LASTEXITCODE -ne 0){throw 'Owned database fixture command failed.'};return $result
}
function Ops([string]$Database,[string]$Command,[string]$DatabaseName='audit',[switch]$ExpectFailure){
    $output=& docker run --rm --network $network --read-only --tmpfs /tmp:rw,noexec,nosuid,nodev,size=32m --tmpfs /restore:rw,noexec,nosuid,nodev,size=256m -v "${backupVolume}:/backups" -v "${keyVolume}:/keys:ro" -e "PGHOST=$Database" -e PGUSER=audit -e "PGDATABASE=$DatabaseName" -e PGPASSWORD -e AGE_RECIPIENT -e BACKUP_SIGNING_KEY_FILE=/keys/sign.pem -e BACKUP_VERIFY_KEY_FILE=/keys/verify.pem -e AGE_IDENTITY_FILE=/keys/identity.age -e RESTORE_ACK=RESTORE_INTO_EMPTY_DATABASE --entrypoint bash pathwise-operations:audit -c $Command 2>&1
    $code=$LASTEXITCODE
    if($ExpectFailure){if($code -eq 0){throw 'A protected restore unexpectedly succeeded.'}}
    elseif($code -ne 0){$output | Write-Output;throw 'Owned backup/restore fixture failed.'}
}
try{
    docker build -f deployment/Dockerfile.operations -t pathwise-operations:audit . *> target/operations-image-verified.log
    if($LASTEXITCODE -ne 0){throw 'Operations image build failed.'}
    docker network create $network | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot create isolated restore network.'}
    foreach($name in @($sourceDb,$targetDb)){
        docker run -d --name $name --network $network --tmpfs /var/lib/postgresql/data:rw,size=256m -e POSTGRES_USER=audit -e POSTGRES_DB=audit -e POSTGRES_PASSWORD postgres:15-alpine | Out-Null
        if($LASTEXITCODE -ne 0){throw 'Cannot start owned restore fixture.'};$created+=$name
        $ready=$false
        for($i=0;$i -lt 30;$i++){docker exec $name psql -XAt -U audit -d audit -c 'SELECT 1' *> $null;if($LASTEXITCODE -eq 0){$ready=$true;break};Start-Sleep -Seconds 1}
        if(!$ready){throw 'Owned PostgreSQL fixture did not start.'}
    }
    docker volume create $backupVolume | Out-Null;docker volume create $keyVolume | Out-Null
    $migrations=Get-ChildItem src/main/resources/db/migration -Filter 'V*.sql' | Sort-Object { [int]([regex]::Match($_.Name,'^V(\d+)').Groups[1].Value) }
    foreach($migration in $migrations){$null=Sql $sourceDb (Get-Content -Raw -LiteralPath $migration.FullName)}
    $schema=([regex]::Match($migrations[-1].Name,'^V(\d+)').Groups[1].Value)
    $null=Sql $sourceDb "CREATE TABLE flyway_schema_history(installed_rank INTEGER,version VARCHAR(50),success BOOLEAN); INSERT INTO flyway_schema_history VALUES(1,'$schema',true);"
    $seed=@'
INSERT INTO users(id,email,password_hash,name) VALUES(101,'deleted@example.test','fixture','Deleted fixture'),(102,'survivor@example.test','fixture','Surviving fixture');
INSERT INTO jobs(id,title,company,location,source,source_job_id) VALUES(1,'Shared role','Owned employer','India','fixture','one'),(2,'Shared role two','Owned employer','India','fixture','two');
INSERT INTO candidate_profiles(id,user_id,summary) VALUES(101,101,'deleted-private-profile'),(102,102,'surviving-private-profile');
INSERT INTO resumes(id,user_id,title,content,is_base,created_at) VALUES(101,101,'Deleted original','deleted-private-evidence',true,CURRENT_TIMESTAMP),(102,102,'Surviving original','surviving-private-evidence',true,CURRENT_TIMESTAMP);
INSERT INTO product_insight_preferences(user_id,enabled,updated_at) VALUES(101,true,CURRENT_TIMESTAMP),(102,true,CURRENT_TIMESTAMP);
INSERT INTO product_usage_events(id,user_id,kind,event_day) VALUES('deleted-usage',101,'VISIT',CURRENT_DATE),('surviving-usage',102,'VISIT',CURRENT_DATE);
INSERT INTO product_feedback(id,user_id,category,message,created_at) VALUES('deleted-feedback',101,'BUG','deleted-private-feedback',CURRENT_TIMESTAMP),('surviving-feedback',102,'EXPERIENCE','surviving-private-feedback',CURRENT_TIMESTAMP);
INSERT INTO workspace_items(user_id,kind,title,content,resume_id,created_at,updated_at,deleted_at) VALUES(101,'RESUME_VERSION','Archived','deleted-archive',101,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP);
INSERT INTO application_drafts(id,user_id,job_id,status,approved,approval_expires_at) VALUES(202,102,1,'SUBMITTING',true,CURRENT_TIMESTAMP+INTERVAL '5 minutes'),(203,102,2,'SUBMIT_QUEUED',true,CURRENT_TIMESTAMP+INTERVAL '5 minutes');
INSERT INTO application_execution_tasks(id,draft_id,payload_hash,action,status,created_at,lease_until) VALUES('running-fixture',202,'fixture','SUBMIT','RUNNING',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP+INTERVAL '3 minutes'),('queued-fixture',203,'fixture','SUBMIT','QUEUED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP+INTERVAL '3 minutes');
INSERT INTO auth_sessions(id,user_id,created_at,expires_at) VALUES('session-fixture',102,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP+INTERVAL '7 days');
INSERT INTO auth_refresh_tokens(token_hash,session_id) VALUES(repeat('a',64),'session-fixture');
INSERT INTO account_action_tokens(token_hash,user_id,purpose,created_at,expires_at) VALUES(repeat('b',64),102,'RESET_PASSWORD',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP+INTERVAL '30 minutes');
'@
    $null=Sql $sourceDb $seed
    docker run --rm --user 0 -v "${keyVolume}:/keys" -v "${backupVolume}:/backups" --entrypoint bash pathwise-operations:audit -c 'umask 077; age-keygen -o /keys/identity.age 2>/dev/null; age-keygen -y /keys/identity.age > /keys/recipient; openssl genpkey -algorithm ED25519 -out /keys/sign.pem; openssl pkey -in /keys/sign.pem -pubout -out /keys/verify.pem; chown -R 10001:10001 /keys; chown 10001:10001 /backups' | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot generate owned fixture keys.'}
    $env:AGE_RECIPIENT=(docker run --rm -v "${keyVolume}:/keys:ro" --entrypoint cat pathwise-operations:audit /keys/recipient).Trim()
    Ops $sourceDb '/opt/pathwise-operations/backup.sh'
    # This deletion happened after the backup. The independent ledger must suppress it on restore.
    $null=Sql $sourceDb "INSERT INTO account_deletion_receipts(id,former_user_id,deleted_at) VALUES('fixture-deletion',101,CURRENT_TIMESTAMP),('post-snapshot-account-deletion',501,CURRENT_TIMESTAMP);"
    Ops $sourceDb '/opt/pathwise-operations/ledger.sh; /opt/pathwise-operations/health.sh; if grep -R -q surviving-private-evidence /backups; then exit 1; fi'
    $restore='export SNAPSHOT_DIR=$(find /backups -maxdepth 1 -type d -name "snapshot-*" | sort | tail -1); export LEDGER_DIR=$(find /backups -maxdepth 1 -type d -name "ledger-*" | sort | tail -1); /opt/pathwise-operations/restore.sh'
    Ops $targetDb $restore
    if((Sql $targetDb 'SELECT count(*) FROM users WHERE id=101') -ne '0'){throw 'Deleted account was resurrected.'}
    if((Sql $targetDb 'SELECT count(*) FROM account_deletion_receipts WHERE former_user_id=101') -ne '1'){throw 'The independent deletion ledger was lost during restore.'}
    if([long](Sql $targetDb "SELECT nextval(pg_get_serial_sequence('users','id'))") -le 501){throw 'Restoration permitted reuse of a post-snapshot deleted account ID.'}
    if((Sql $targetDb 'SELECT content FROM resumes WHERE id=102') -ne 'surviving-private-evidence'){throw 'Surviving content changed.'}
    if((Sql $targetDb 'SELECT count(*) FROM jobs') -ne '2'){throw 'Shared catalog changed.'}
    foreach($table in @('product_insight_preferences','product_usage_events','product_feedback')){if((Sql $targetDb "SELECT count(*) FROM $table WHERE user_id=101") -ne '0' -or (Sql $targetDb "SELECT count(*) FROM $table WHERE user_id=102") -ne '1'){throw 'Feedback/usage privacy was not preserved across restore.'}}
    if((Sql $targetDb "SELECT status FROM application_drafts WHERE id=202") -ne 'UNCERTAIN'){throw 'Running submission uncertainty was lost.'}
    if((Sql $targetDb "SELECT status FROM application_drafts WHERE id=203") -ne 'CANCELLED'){throw 'Queued submission was reactivated.'}
    if((Sql $targetDb 'SELECT count(*) FROM auth_refresh_tokens') -ne '0'){throw 'Old credentials survived restore.'}
    if((Sql $targetDb 'SELECT count(*) FROM account_action_tokens') -ne '0'){throw 'Old recovery links survived restore.'}
    Ops $targetDb $restore -ExpectFailure
    docker exec $targetDb createdb -U audit tampered
    if($LASTEXITCODE -ne 0){throw 'Cannot create empty integrity-test target.'}
    Ops $sourceDb 'file=$(find /backups -name database.dump.age | head -1); printf X | dd of="$file" bs=1 seek=50 count=1 conv=notrunc 2>/dev/null'
    Ops $targetDb $restore -DatabaseName tampered -ExpectFailure
    $empty='SELECT count(*) FROM pg_tables WHERE schemaname=''public'';' | docker exec -i $targetDb psql -XAt -U audit -d tampered
    if($empty -ne '0'){throw 'Tampered archive altered the target.'}
    docker exec $targetDb createdb -U audit incomplete_schema
    if($LASTEXITCODE -ne 0){throw 'Cannot create empty rollback-test target.'}
    $null=Sql $sourceDb 'DROP TABLE application_preparation_events;'
    Ops $sourceDb '/opt/pathwise-operations/backup.sh; /opt/pathwise-operations/ledger.sh'
    Ops $targetDb $restore -DatabaseName incomplete_schema -ExpectFailure
    $empty='SELECT count(*) FROM pg_tables WHERE schemaname=''public'';' | docker exec -i $targetDb psql -XAt -U audit -d incomplete_schema
    if($empty -ne '0'){throw 'Failed deletion reconciliation left a partially restored database.'}
    Write-Output 'Backup/restore passed: encryption, signed integrity, real restore, deletion replay, shared-data preservation, credential/approval invalidation, non-empty and tamper refusal, and atomic rollback on failed reconciliation.'
}finally{
    foreach($container in $created){docker rm -f $container | Out-Null}
    foreach($volume in @($backupVolume,$keyVolume)){docker volume rm $volume *> $null}
    docker network rm $network *> $null
    Remove-Item Env:PGPASSWORD,Env:POSTGRES_PASSWORD,Env:AGE_RECIPIENT -ErrorAction SilentlyContinue
}
