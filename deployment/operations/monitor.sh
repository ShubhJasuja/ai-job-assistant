#!/bin/bash
set -euo pipefail
umask 077
state_dir="${MONITOR_STATE_DIR:-/state}"
mkdir -p "$state_dir"
while true; do
  app=healthy;backup=healthy;sources=healthy;mail=healthy;degraded=0;queue_issues=0
  curl --max-time 5 --fail --silent "${READINESS_URL:-http://frontend/actuator/health/readiness}" > /dev/null || app=unhealthy
  /opt/pathwise-operations/health.sh > /dev/null 2>&1 || backup=unhealthy
  if ! degraded=$(psql -XAt -v ON_ERROR_STOP=1 -c "SELECT count(*) FROM job_source_syncs WHERE consecutive_failures>=3 OR (coalesce(last_success_at,last_attempt_at)<CURRENT_TIMESTAMP-CASE WHEN source='jooble' THEN INTERVAL '36 hours' ELSE INTERVAL '6 hours' END)" 2>/dev/null); then sources=unhealthy;degraded=0;fi
  [[ "$degraded" =~ ^[0-9]+$ ]] || { sources=unhealthy;degraded=0; }
  (( degraded==0 )) || sources=unhealthy
  if [[ "${ACCOUNT_MAIL_ENABLED:-false}" == true ]]; then
    if ! queue_issues=$(psql -XAt -v ON_ERROR_STOP=1 -c "SELECT count(*) FROM outbound_emails WHERE (state='PENDING' AND created_at<CURRENT_TIMESTAMP-INTERVAL '10 minutes' AND next_attempt_at<=CURRENT_TIMESTAMP) OR (state='FAILED' AND created_at>CURRENT_TIMESTAMP-INTERVAL '1 hour')" 2>/dev/null); then mail=unhealthy;queue_issues=0;fi
    [[ "$queue_issues" =~ ^[0-9]+$ ]] || { mail=unhealthy;queue_issues=0; }
    (( queue_issues==0 )) || mail=unhealthy
  fi
  state="$app/$backup/$sources/$mail"
  previous='';[[ ! -f "$state_dir/last-notified" ]] || { read -r previous < "$state_dir/last-notified" || true; }
  healthy=healthy/healthy/healthy/healthy
  [[ -z "$previous" || "$previous" == */*/*/* ]] || previous="$previous/healthy"
  if [[ "$state" != "$previous" && ( -n "$previous" || "$state" != "$healthy" ) ]]; then
    if [[ -n "${MONITOR_WEBHOOK_URL:-}" ]]; then
      [[ "$MONITOR_WEBHOOK_URL" == https://* || "${MONITOR_TEST_ALLOW_HTTP:-false}" == true ]] || { echo 'Monitoring requires an HTTPS webhook.' >&2; exit 1; }
      if [[ ! -s "$state_dir/pending-state" || ! -s "$state_dir/event-id" || $(cat "$state_dir/pending-state") != "$state" ]]; then
        cat /proc/sys/kernel/random/uuid > "$state_dir/event-id.tmp"
        mv "$state_dir/event-id.tmp" "$state_dir/event-id"
        printf '%s\n' "$state" > "$state_dir/pending-state.tmp"
        mv "$state_dir/pending-state.tmp" "$state_dir/pending-state"
      fi
      event_id=$(cat "$state_dir/event-id")
      jq -n --arg id "$event_id" --arg state "$state" --arg observedAt "$(date -u +%FT%TZ)" --argjson sourceFailures "$degraded" --argjson queueIssues "$queue_issues" '{product:"Pathwise",eventId:$id,state:$state,observedAt:$observedAt,degradedSources:$sourceFailures,mailQueueIssues:$queueIssues}' > "$state_dir/payload.json"
      if curl --max-time 10 --fail --silent --output /dev/null -X POST -H 'Content-Type: application/json' -H "X-Pathwise-Event-ID: $event_id" --data-binary "@$state_dir/payload.json" "$MONITOR_WEBHOOK_URL"; then
        printf '%s\n' "$state" > "$state_dir/last-notified.tmp"
        mv "$state_dir/last-notified.tmp" "$state_dir/last-notified"
      else echo 'Monitoring delivery failed; retrying on the next check.' >&2;fi
    else echo "Pathwise dependency state: $state (webhook not configured)." >&2;fi
  elif [[ -z "$previous" ]]; then printf '%s\n' "$state" > "$state_dir/last-notified.tmp";mv "$state_dir/last-notified.tmp" "$state_dir/last-notified";fi
  date -u +%s > "$state_dir/heartbeat.tmp"
  mv "$state_dir/heartbeat.tmp" "$state_dir/heartbeat"
  [[ "${MONITOR_ONCE:-false}" != true ]] || exit 0
  sleep 60
done
