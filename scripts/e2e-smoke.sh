#!/usr/bin/env bash
# =============================================================================
# scripts/e2e-smoke.sh
#
# End-to-end smoke test against the running docker compose stack.
# Requires: bash, curl, jq
#
# Usage:
#   bash scripts/e2e-smoke.sh
#
# Environment (optional overrides):
#   API_URL      default http://localhost:8080/api
#   MAILPIT_URL  default http://localhost:8025
# =============================================================================

set -euo pipefail

API_URL="${API_URL:-http://localhost:8080/api}"
MAILPIT_URL="${MAILPIT_URL:-http://localhost:8025}"

PASS=0
FAIL=0

# ── Colour helpers ────────────────────────────────────────────────────────────
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

pass() { echo -e "${GREEN}[PASS]${NC} $1"; ((PASS++)); }
fail() { echo -e "${RED}[FAIL]${NC} $1"; ((FAIL++)); }
info() { echo -e "${YELLOW}[INFO]${NC} $1"; }

# ── Helpers ───────────────────────────────────────────────────────────────────
# Poll Mailpit for the latest email to a given address, extract a field using jq
# Usage: poll_mailpit_field <to_address> <jq_filter> [max_wait_seconds]
poll_mailpit_field() {
  local to="$1"
  local jq_filter="$2"
  local max_wait="${3:-20}"
  local waited=0
  while [ $waited -lt $max_wait ]; do
    local result
    result=$(curl -sf "${MAILPIT_URL}/api/v1/messages" | \
      jq -r --arg to "$to" \
        "[.messages[] | select(.To[].Address == \$to)] | first | ${jq_filter}" 2>/dev/null || true)
    if [ -n "$result" ] && [ "$result" != "null" ]; then
      echo "$result"
      return 0
    fi
    sleep 2
    ((waited+=2))
  done
  echo ""  # empty string signals timeout
  return 1
}

# Delete all Mailpit messages (to keep tests isolated)
mailpit_delete_all() {
  curl -sf -X DELETE "${MAILPIT_URL}/api/v1/messages" >/dev/null 2>&1 || true
}

# Extract 6-digit OTP from email body text stored in Mailpit
# Mailpit /api/v1/message/<id> returns a full message; we read the text part.
extract_otp_from_mailpit() {
  local email_addr="$1"
  local msg_id
  msg_id=$(curl -sf "${MAILPIT_URL}/api/v1/messages" | \
    jq -r --arg to "$email_addr" \
      '[.messages[] | select(.To[].Address == $to)] | first | .ID' 2>/dev/null || echo "")
  if [ -z "$msg_id" ] || [ "$msg_id" = "null" ]; then
    echo ""
    return 1
  fi
  # Pull the plain-text body; grep out the 6-digit OTP
  local body
  body=$(curl -sf "${MAILPIT_URL}/api/v1/message/${msg_id}" | jq -r '.Text' 2>/dev/null || echo "")
  echo "$body" | grep -oE '\b[0-9]{6}\b' | head -1
}

# Extract reset token from reset-password email (it appears as a URL query param ?token=...)
extract_reset_token_from_mailpit() {
  local email_addr="$1"
  local msg_id
  msg_id=$(curl -sf "${MAILPIT_URL}/api/v1/messages" | \
    jq -r --arg to "$email_addr" \
      '[.messages[] | select(.To[].Address == $to)] | first | .ID' 2>/dev/null || echo "")
  if [ -z "$msg_id" ] || [ "$msg_id" = "null" ]; then
    echo ""
    return 1
  fi
  local body
  body=$(curl -sf "${MAILPIT_URL}/api/v1/message/${msg_id}" | jq -r '.Text' 2>/dev/null || echo "")
  # Extract value of ?token=<...> from the reset link
  echo "$body" | grep -oE 'token=[A-Za-z0-9_\-]+' | head -1 | cut -d= -f2
}

# Generate a unique test email
unique_email() {
  echo "smoke-$(date +%s%N | md5sum | head -c 8)@example.com"
}

# ── Wait for the stack to be ready ───────────────────────────────────────────
info "Waiting for API to be ready..."
for i in $(seq 1 30); do
  if curl -sf "${API_URL}/auth/verify-email" >/dev/null 2>&1; then
    info "API is up."
    break
  fi
  if [ "$i" -eq 30 ]; then
    fail "API did not become ready in time. Is the stack running?"
    exit 1
  fi
  sleep 2
done

info "Waiting for Mailpit to be ready..."
for i in $(seq 1 15); do
  if curl -sf "${MAILPIT_URL}/api/v1/info" >/dev/null 2>&1; then
    info "Mailpit is up."
    break
  fi
  if [ "$i" -eq 15 ]; then
    fail "Mailpit did not become ready."
    exit 1
  fi
  sleep 2
done

echo ""
echo "============================================================"
echo " KestrelPrep End-to-End Smoke Test"
echo "============================================================"

# =============================================================================
# Step 1: Sign up — assert generic response
# =============================================================================
info "Step 1: Signup"
mailpit_delete_all
TEST_EMAIL=$(unique_email)

SIGNUP_RESP=$(curl -sf -X POST "${API_URL}/auth/signup" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${TEST_EMAIL}\",\"password\":\"SmokeTestPassword1#\",\"name\":\"Smoke Test\"}" 2>&1)

if echo "$SIGNUP_RESP" | jq -e '.success == true' >/dev/null 2>&1; then
  pass "Step 1a: Signup returns success=true"
else
  fail "Step 1a: Signup did not return success=true. Response: $SIGNUP_RESP"
fi

# Ensure the response doesn't leak OTP or email existence info
if echo "$SIGNUP_RESP" | grep -qiE '"otp"|"exists"|"registered"'; then
  fail "Step 1b: Response leaks account existence information"
else
  pass "Step 1b: Response does not leak account info (enumeration-safe)"
fi

# =============================================================================
# Step 2: Poll Mailpit, extract OTP, verify it
# =============================================================================
info "Step 2: OTP verification"
OTP=""
for i in $(seq 1 8); do
  OTP=$(extract_otp_from_mailpit "$TEST_EMAIL" 2>/dev/null || echo "")
  if [ -n "$OTP" ]; then break; fi
  sleep 2
done

if [ -z "$OTP" ]; then
  fail "Step 2a: OTP email not received within 16 seconds"
else
  pass "Step 2a: OTP email received from Mailpit"
fi

if [[ "$OTP" =~ ^[0-9]{6}$ ]]; then
  pass "Step 2b: OTP is a 6-digit code (format OK)"
else
  fail "Step 2b: OTP format unexpected: [REDACTED]"
fi

VERIFY_RESP=$(curl -sf -X POST "${API_URL}/auth/verify-otp" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${TEST_EMAIL}\",\"otp\":\"${OTP}\"}" 2>&1)

if echo "$VERIFY_RESP" | jq -e '.success == true' >/dev/null 2>&1; then
  pass "Step 2c: OTP verification returns success=true"
else
  fail "Step 2c: OTP verification failed. Response: $VERIFY_RESP"
fi

# =============================================================================
# Step 3: Login checks
# =============================================================================
info "Step 3: Login"

# 3a: Login BEFORE verification with a different (unverified) user
mailpit_delete_all
UNVERIFIED_EMAIL=$(unique_email)
curl -sf -X POST "${API_URL}/auth/signup" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${UNVERIFIED_EMAIL}\",\"password\":\"SmokeTestPassword1#\"}" >/dev/null

LOGIN_403_HTTP=$(curl -s -o /dev/null -w "%{http_code}" -X POST "${API_URL}/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${UNVERIFIED_EMAIL}\",\"password\":\"SmokeTestPassword1#\"}")

if [ "$LOGIN_403_HTTP" = "403" ]; then
  pass "Step 3a: Unverified login returns 403"
else
  fail "Step 3a: Expected 403, got $LOGIN_403_HTTP"
fi

# 3b: Login AFTER verification (verified user from Step 2)
LOGIN_RESP=$(curl -sf -X POST "${API_URL}/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${TEST_EMAIL}\",\"password\":\"SmokeTestPassword1#\"}" 2>&1)

ACCESS_TOKEN=$(echo "$LOGIN_RESP" | jq -r '.token // empty' 2>/dev/null)
REFRESH_TOKEN=$(echo "$LOGIN_RESP" | jq -r '.refreshToken // empty' 2>/dev/null)

if [ -n "$ACCESS_TOKEN" ] && [ "$ACCESS_TOKEN" != "null" ]; then
  pass "Step 3b: Login returns access token"
else
  fail "Step 3b: Login did not return access token. Response: $LOGIN_RESP"
fi

if [ -n "$REFRESH_TOKEN" ] && [ "$REFRESH_TOKEN" != "null" ]; then
  pass "Step 3c: Login returns refresh token"
else
  fail "Step 3c: Login did not return refresh token"
fi

# =============================================================================
# Step 4: Protected endpoint + token rotation
# =============================================================================
info "Step 4: Protected endpoint & refresh token rotation"

# 4a: Call a protected endpoint with the access token
PROTECTED_HTTP=$(curl -s -o /dev/null -w "%{http_code}" \
  -H "Authorization: Bearer ${ACCESS_TOKEN}" \
  "${API_URL}/profile/me" 2>/dev/null || echo "000")

# 200 or 404 both mean the auth filter passed; 401/403 means it was rejected
if [ "$PROTECTED_HTTP" = "200" ] || [ "$PROTECTED_HTTP" = "404" ]; then
  pass "Step 4a: Protected endpoint accepts valid access token (HTTP $PROTECTED_HTTP)"
else
  fail "Step 4a: Protected endpoint rejected valid token (HTTP $PROTECTED_HTTP)"
fi

# 4b: Rotate the refresh token
REFRESH_RESP=$(curl -sf -X POST "${API_URL}/auth/refresh" \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"${REFRESH_TOKEN}\"}" 2>&1)

NEW_ACCESS_TOKEN=$(echo "$REFRESH_RESP" | jq -r '.token // empty' 2>/dev/null)
NEW_REFRESH_TOKEN=$(echo "$REFRESH_RESP" | jq -r '.refreshToken // empty' 2>/dev/null)

if [ -n "$NEW_REFRESH_TOKEN" ] && [ "$NEW_REFRESH_TOKEN" != "$REFRESH_TOKEN" ]; then
  pass "Step 4b: Refresh issues a new (distinct) refresh token"
else
  fail "Step 4b: Refresh token rotation failed. Response: $REFRESH_RESP"
fi

# 4c: Old refresh token is now rejected (replay attack)
OLD_REPLAY_HTTP=$(curl -s -o /dev/null -w "%{http_code}" \
  -X POST "${API_URL}/auth/refresh" \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"${REFRESH_TOKEN}\"}")

if [ "$OLD_REPLAY_HTTP" = "401" ]; then
  pass "Step 4c: Old refresh token correctly rejected after rotation (401)"
else
  fail "Step 4c: Old refresh token replay returned $OLD_REPLAY_HTTP (expected 401)"
fi

# =============================================================================
# Step 5: Password reset flow
# =============================================================================
info "Step 5: Password reset"
mailpit_delete_all
OLD_REFRESH="$NEW_REFRESH_TOKEN"
OLD_ACCESS="$NEW_ACCESS_TOKEN"

curl -sf -X POST "${API_URL}/auth/forgot-password" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${TEST_EMAIL}\"}" >/dev/null

RESET_TOKEN=""
for i in $(seq 1 8); do
  RESET_TOKEN=$(extract_reset_token_from_mailpit "$TEST_EMAIL" 2>/dev/null || echo "")
  if [ -n "$RESET_TOKEN" ]; then break; fi
  sleep 2
done

if [ -n "$RESET_TOKEN" ]; then
  pass "Step 5a: Reset token received in email"
else
  fail "Step 5a: Reset token email not received"
fi

RESET_RESP=$(curl -sf -X POST "${API_URL}/auth/reset-password" \
  -H "Content-Type: application/json" \
  -d "{\"token\":\"${RESET_TOKEN}\",\"password\":\"NewSmokePassword99#\"}" 2>&1)

if echo "$RESET_RESP" | jq -e '.success == true' >/dev/null 2>&1; then
  pass "Step 5b: Password reset succeeds"
else
  fail "Step 5b: Password reset failed. Response: $RESET_RESP"
fi

# 5c: Old access token rejected (tokenVersion mismatch)
OLD_ACCESS_HTTP=$(curl -s -o /dev/null -w "%{http_code}" \
  -H "Authorization: Bearer ${OLD_ACCESS}" \
  "${API_URL}/profile/me")

if [ "$OLD_ACCESS_HTTP" = "401" ]; then
  pass "Step 5c: Old access token rejected after password reset (401)"
else
  fail "Step 5c: Old access token still accepted after reset (HTTP $OLD_ACCESS_HTTP)"
fi

# 5d: Old refresh token rejected
OLD_REFRESH_HTTP=$(curl -s -o /dev/null -w "%{http_code}" \
  -X POST "${API_URL}/auth/refresh" \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"${OLD_REFRESH}\"}")

if [ "$OLD_REFRESH_HTTP" = "401" ]; then
  pass "Step 5d: Old refresh token rejected after password reset (401)"
else
  fail "Step 5d: Old refresh token still accepted after reset (HTTP $OLD_REFRESH_HTTP)"
fi

# 5e: Login with new password works
LOGIN_NEW=$(curl -sf -X POST "${API_URL}/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${TEST_EMAIL}\",\"password\":\"NewSmokePassword99#\"}" 2>&1)

if echo "$LOGIN_NEW" | jq -e '.token != null' >/dev/null 2>&1; then
  pass "Step 5e: Login with new password succeeds"
else
  fail "Step 5e: Login with new password failed. Response: $LOGIN_NEW"
fi

# 5f: "Password changed" confirmation email
CHANGED_EMAIL_SUBJECT=$(poll_mailpit_field "$TEST_EMAIL" ".Subject" 15 2>/dev/null || echo "")
if echo "$CHANGED_EMAIL_SUBJECT" | grep -qi "password"; then
  pass "Step 5f: Password-changed confirmation email received"
else
  # Not all implementations send a confirmation; warn but don't hard-fail
  info "Step 5f: No password-changed email found (subject: '${CHANGED_EMAIL_SUBJECT:-none}') — may be expected"
fi

# =============================================================================
# Step 6: Wrong OTP five times → 429
# =============================================================================
info "Step 6: OTP lockout after 5 wrong attempts"
mailpit_delete_all
LOCKOUT_EMAIL=$(unique_email)
curl -sf -X POST "${API_URL}/auth/signup" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${LOCKOUT_EMAIL}\",\"password\":\"SmokeTestPassword1#\"}" >/dev/null

LAST_HTTP=200
for attempt in 1 2 3 4 5; do
  LAST_HTTP=$(curl -s -o /dev/null -w "%{http_code}" \
    -X POST "${API_URL}/auth/verify-otp" \
    -H "Content-Type: application/json" \
    -d "{\"email\":\"${LOCKOUT_EMAIL}\",\"otp\":\"000000\"}")
done

if [ "$LAST_HTTP" = "429" ]; then
  pass "Step 6: 5th wrong OTP returns 429 Too Many Requests"
else
  fail "Step 6: Expected 429 after 5 wrong OTPs, got $LAST_HTTP"
fi

# =============================================================================
# Step 7: Kafka buffering — kill worker, sign up, restart worker, email arrives
# =============================================================================
info "Step 7: Kafka buffering (kill worker → signup → restart worker → email arrives)"
mailpit_delete_all
BUFFER_EMAIL=$(unique_email)

# Kill the worker container
if docker compose stop worker >/dev/null 2>&1; then
  info "Worker container stopped"
else
  info "Could not stop worker (may not be named 'worker' — skipping buffering test)"
  FAIL=$((FAIL+1))
fi

# Signup while worker is down (Kafka holds the message)
curl -sf -X POST "${API_URL}/auth/signup" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${BUFFER_EMAIL}\",\"password\":\"SmokeTestPassword1#\"}" >/dev/null

# Restart worker
docker compose start worker >/dev/null 2>&1 || true
info "Worker restarted; waiting up to 20 s for email..."

BUFFERED_OTP=""
for i in $(seq 1 10); do
  BUFFERED_OTP=$(extract_otp_from_mailpit "$BUFFER_EMAIL" 2>/dev/null || echo "")
  if [ -n "$BUFFERED_OTP" ]; then break; fi
  sleep 2
done

if [ -n "$BUFFERED_OTP" ]; then
  pass "Step 7: Email arrived after worker restart (Kafka buffering works)"
else
  fail "Step 7: Email did NOT arrive after worker restart within 20 s"
fi

# =============================================================================
# Summary
# =============================================================================
echo ""
echo "============================================================"
echo " Results: ${PASS} passed, ${FAIL} failed"
echo "============================================================"

if [ "$FAIL" -gt 0 ]; then
  exit 1
fi
exit 0
