DO $$
DECLARE owner_id BIGINT;
BEGIN
  FOR owner_id IN SELECT DISTINCT former_user_id FROM restored_deletions LOOP
    DELETE FROM application_execution_tasks WHERE draft_id IN (SELECT id FROM application_drafts WHERE user_id=owner_id);
    DELETE FROM application_preparation_events WHERE draft_id IN (SELECT id FROM application_drafts WHERE user_id=owner_id);
    DELETE FROM application_drafts WHERE user_id=owner_id;
    DELETE FROM application_events WHERE application_id IN (SELECT id FROM applications WHERE user_id=owner_id);
    DELETE FROM applications WHERE user_id=owner_id;
    DELETE FROM workspace_items WHERE user_id=owner_id;
    DELETE FROM cover_letters WHERE user_id=owner_id;
    DELETE FROM interview_preparation WHERE user_id=owner_id;
    DELETE FROM job_user_states WHERE user_id=owner_id;
    DELETE FROM job_matches WHERE user_id=owner_id;
    UPDATE resumes SET base_resume_id=NULL WHERE user_id=owner_id;
    DELETE FROM resumes WHERE user_id=owner_id;
    DELETE FROM educations WHERE profile_id IN (SELECT id FROM candidate_profiles WHERE user_id=owner_id);
    DELETE FROM experiences WHERE profile_id IN (SELECT id FROM candidate_profiles WHERE user_id=owner_id);
    DELETE FROM projects WHERE profile_id IN (SELECT id FROM candidate_profiles WHERE user_id=owner_id);
    DELETE FROM skills WHERE profile_id IN (SELECT id FROM candidate_profiles WHERE user_id=owner_id);
    DELETE FROM preferences WHERE profile_id IN (SELECT id FROM candidate_profiles WHERE user_id=owner_id);
    DELETE FROM candidate_profiles WHERE user_id=owner_id;
    DELETE FROM auth_refresh_tokens WHERE session_id IN (SELECT id FROM auth_sessions WHERE user_id=owner_id);
    DELETE FROM auth_sessions WHERE user_id=owner_id;
    DELETE FROM account_action_tokens WHERE user_id=owner_id;
    DELETE FROM outbound_emails WHERE user_id=owner_id;
    DELETE FROM users WHERE id=owner_id;
  END LOOP;
END $$;
-- Preserve post-snapshot deletions for the next backup and any later restore.
INSERT INTO account_deletion_receipts(id,former_user_id,deleted_at)
SELECT md5('restored-deletion:'||d.former_user_id::text),d.former_user_id,max(d.deleted_at)
FROM restored_deletions d
WHERE NOT EXISTS (SELECT 1 FROM account_deletion_receipts r WHERE r.former_user_id=d.former_user_id)
GROUP BY d.former_user_id;
-- Accounts created/deleted after the snapshot may have IDs above its sequence.
-- Never let a new signup reuse an ID still present in the deletion ledger.
DO $$
DECLARE sequence_name TEXT:=pg_get_serial_sequence('users','id'); previous_value BIGINT; ceiling BIGINT;
BEGIN
  EXECUTE format('SELECT last_value FROM %s',sequence_name) INTO previous_value;
  SELECT greatest(previous_value,coalesce((SELECT max(id) FROM users),1),coalesce((SELECT max(former_user_id) FROM account_deletion_receipts),1)) INTO ceiling;
  PERFORM setval(sequence_name::regclass,ceiling,true);
END $$;
-- Restored credentials and exact submission approvals must never become live again.
UPDATE users SET auth_version=auth_version+1;
UPDATE auth_sessions SET revoked_at=CURRENT_TIMESTAMP WHERE revoked_at IS NULL;
DELETE FROM auth_refresh_tokens;
DELETE FROM account_action_tokens;
UPDATE outbound_emails SET state='CANCELLED',encrypted_body=NULL WHERE state='PENDING';
INSERT INTO application_preparation_events(draft_id,status,payload_hash,attempt_id,created_at)
SELECT t.draft_id,CASE WHEN t.status='RUNNING' AND t.action='SUBMIT' THEN 'RESTORE_UNCERTAIN' ELSE 'RESTORE_CANCELLED' END,d.version_hash,t.id,CURRENT_TIMESTAMP
FROM application_execution_tasks t JOIN application_drafts d ON d.id=t.draft_id WHERE t.status IN ('QUEUED','RUNNING');
UPDATE application_drafts SET status='UNCERTAIN',approved=FALSE,approval_expires_at=NULL,active_task_id=NULL
WHERE id IN (SELECT draft_id FROM application_execution_tasks WHERE status='RUNNING' AND action='SUBMIT');
UPDATE application_drafts SET status='CANCELLED',approved=FALSE,approval_expires_at=NULL,active_task_id=NULL
WHERE id IN (SELECT draft_id FROM application_execution_tasks WHERE status IN ('QUEUED','RUNNING')) AND status<>'UNCERTAIN';
UPDATE application_execution_tasks SET status='EXPIRED',cancelled=TRUE WHERE status IN ('QUEUED','RUNNING');
UPDATE application_drafts SET approved=FALSE,approval_expires_at=NULL;
COMMIT;
