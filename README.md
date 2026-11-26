# KestrelPrep Backend

AI-powered interview preparation platform with production-ready email authentication.

---

## Architecture

```mermaid
flowchart LR
    Client["Browser / Mobile"]
    API["API\nSpring Boot :8080\nprofile=api"]
    Mongo[("MongoDB\n:27017")]
    Redis[("Redis\n:6379")]
    Kafka["Kafka\nKRaft :9092"]
    Worker["Email Worker\nSpring Boot\nprofile=worker"]
    Mailpit["Mailpit\n(dev only)"]
    SMTP["SMTP / Resend\n(production)"]

    Client -->|HTTPS| API
    API -->|reads/writes users,\nrefresh tokens| Mongo
    API -->|OTP store,\nrate limits,\ntoken cache| Redis
    API -->|publishes EmailNotificationEvent| Kafka
    Worker -->|consumes events| Kafka
    Worker -->|idempotency keys| Redis
    Worker -->|sends emails| Mailpit
    Worker -->|sends emails| SMTP
```

---

## Quick Start (6 commands)

```bash
# 1. Copy and fill in environment variables
cp .env.example .env
#    Edit .env — at minimum set JWT_SECRET, OTP_HMAC_SECRET, REDIS_PASSWORD,
#    MONGO_ROOT_USER, MONGO_ROOT_PASSWORD. Generate secrets with:
#    openssl rand -base64 48   (for JWT_SECRET and OTP_HMAC_SECRET)
#    openssl rand -base64 32   (for REDIS_PASSWORD and MONGO_ROOT_PASSWORD)

# 2. Build the image and start all services
docker compose up --build -d

# 3. Watch logs until the API is healthy (~60 s first run)
docker compose logs -f api

# 4. Run the smoke test (bash + curl + jq required)
bash scripts/e2e-smoke.sh

# 5. Open the Mailpit UI to inspect captured emails
open http://localhost:8025        # macOS
xdg-open http://localhost:8025    # Linux
start http://localhost:8025       # Windows

# 6. Call the API (example)
curl -X POST http://localhost:8080/api/auth/signup \
     -H "Content-Type: application/json" \
     -d '{"email":"you@example.com","password":"YourPassword1#","name":"Your Name"}'
```

> [!NOTE]
> The `docker-compose.override.yml` file (auto-loaded in dev) also publishes
> Mongo at `localhost:27017`, Redis at `localhost:6379`, and Kafka at `localhost:29092`
> so you can connect with host-side tools (Compass, redis-cli, kafkacat).

---

## Endpoint Reference

All auth routes are under `/api/auth`. Protected routes require `Authorization: Bearer <token>`.

| Method | Path | Auth | Request body | Success response |
|--------|------|------|-------------|-----------------|
| `POST` | `/api/auth/signup` | No | `{"email","password","name","targetRole"}` | `200 {"success":true,"message":"If this email…"}` |
| `POST` | `/api/auth/verify-otp` | No | `{"email","otp"}` | `200 {"success":true}` |
| `POST` | `/api/auth/resend-otp` | No | `{"email"}` | `200 {"success":true}` |
| `POST` | `/api/auth/login` | No | `{"email","password"}` | `200 {"token","refreshToken","user":{…}}` |
| `POST` | `/api/auth/refresh` | No | `{"refreshToken"}` | `200 {"token","refreshToken","user":{…}}` |
| `POST` | `/api/auth/logout` | No | `{"refreshToken"}` | `200 {"success":true}` |
| `POST` | `/api/auth/logout-all` | Yes | — | `200 {"success":true}` |
| `POST` | `/api/auth/forgot-password` | No | `{"email"}` | `200 {"success":true,"message":"If this email…"}` |
| `POST` | `/api/auth/reset-password` | No | `{"token","password"}` | `200 {"success":true}` |
| `GET`  | `/api/profile/me` | Yes | — | `200 {user profile}` |
| `POST` | `/api/interview/start` | Yes | `{…interview config…}` | `200 {interview}` |

### Error shape

```json
{ "success": false, "message": "Human-readable reason" }
```

HTTP status codes: `400` bad request, `401` unauthorized, `403` forbidden (unverified),
`409` conflict, `429` rate limited, `500` server error.

---

## Local Email Testing

### Mailpit (default, zero configuration)

The compose stack starts [Mailpit](https://mailpit.axllent.org/) as the SMTP server.
All outgoing email is captured and shown at **http://localhost:8025**.
No real emails are ever sent. Your `.env` default (`SMTP_HOST=mailpit SMTP_PORT=1025`) is already wired.

### Real inbox in dev — Gmail SMTP

To test against a real inbox during development:

1. Enable 2-Step Verification on your Google account.
2. Generate an **App Password** at https://myaccount.google.com/apppasswords
   (select "Mail" + "Other" and give it a name).
3. In your `.env`:
   ```
   SMTP_HOST=smtp.gmail.com
   SMTP_PORT=587
   SMTP_USER=you@gmail.com
   SMTP_PASS=your-16-char-app-password
   SMTP_STARTTLS=true
   EMAIL_FROM=you@gmail.com
   ```

> [!WARNING]
> Gmail free accounts are limited to **~500 emails/day**. Emails may land in spam
> for new senders. This is not suitable for production traffic.

---

## Production Email

Use a transactional email service with your own domain:

| Provider | Notes |
|----------|-------|
| **Resend** | Set `EMAIL_PROVIDER=resend`, `RESEND_API_KEY=re_...` |
| **AWS SES** | Low cost at scale; needs SES production access (out of sandbox) |
| **SendGrid** | Set `EMAIL_PROVIDER=sendgrid`, `SENDGRID_API_KEY=SG...` |

### DNS records (required for deliverability)

Set these on your sending domain (`mail.yourdomain.com`):

- **SPF** — `v=spf1 include:_spf.resend.com ~all`  
- **DKIM** — CNAME records provided by your email provider  
- **DMARC** — `v=DMARC1; p=quarantine; rua=mailto:dmarc@yourdomain.com`
- **Subdomain** — use a dedicated sending subdomain (`mail.` or `em.`) to
  isolate reputation from your main domain.

Handle **bounces** and **spam complaints** via provider webhooks to suppress
future sends to those addresses.

---

## Production Hardening Checklist

> [!IMPORTANT]
> Complete these before going live.

### Infrastructure

- [ ] **No host ports** for Mongo, Redis, Kafka — do not deploy `docker-compose.override.yml`.
- [ ] **TLS in front of the API** — run nginx/Caddy/ALB as a TLS terminator.
  Enable HSTS only over HTTPS (the header is already set by `SecurityConfig`).
- [ ] **Redis auth + TLS** — `requirepass` is already set; add `--tls-port` and certs for
  in-flight encryption.
- [ ] **Kafka auth** — add SASL/SCRAM or mutual TLS between api/worker and broker.
- [ ] **Managed secrets** — use AWS Secrets Manager, Vault, or GCP Secret Manager
  instead of `.env` files on the host.
- [ ] **TRUSTED_PROXIES** — set to the real IP(s) of your load balancer so
  `ClientIpResolver` trusts `X-Forwarded-For` only from known proxies.
- [ ] **Kafka topic retention** — verify `email.notifications` retention is 24 h
  (`retention.ms=86400000`). Increase if workers are expected to be down longer.

### Monitoring

- [ ] **DLQ size alert** — alert when `email.notifications.dlq` has unread messages.
- [ ] **Consumer lag** — alert when the `email-service` group falls behind.
- [ ] **Auth failure counters** — track `5xx` on `/api/auth/login`, `429` rate-limit hits.
- [ ] **MongoDB backups** — enable Atlas continuous backup or `mongodump` to S3.

---

## Operations

### Inspect and replay the DLQ

```bash
# List DLQ messages (kafkacat on host, via localhost:29092)
kafkacat -b localhost:29092 -t email.notifications.dlq -C -e -o beginning

# The x-exception-class header tells you why it landed in the DLQ.
# To replay: produce the message back to email.notifications after fixing the root cause.
kafkacat -b localhost:29092 -t email.notifications -P < message.json
```

> [!CAUTION]
> **Do not replay stale OTP events.** The worker drops `SIGNUP_OTP` events older than
> 5 minutes and `PASSWORD_RESET` events older than 15 minutes. Replaying them simply
> causes a clean `ack` with no email sent. To re-send, have the user request a new OTP.

### Rotate `JWT_SECRET`

1. Set the new value in your secrets manager / `.env`.
2. Restart the API container.
3. **All active sessions are immediately invalidated** — every user must log in again.
   There is no migration path; this is intentional (emergency key rotation).

### Rotate `OTP_HMAC_SECRET`

1. Set the new value and restart the worker.
2. **Only pending (unverified) OTPs in Redis are invalidated** — users mid-signup
   receive an "invalid code" error and must request a new OTP.
3. Verified users and refresh tokens are unaffected.

### Scale the worker

```bash
# Up to 3 replicas = number of topic partitions
docker compose up --scale worker=3 -d
```

Each replica gets one Kafka partition. Scaling beyond 3 has no effect until partitions
are increased.

---

## Troubleshooting

| Symptom | Likely cause | Fix |
|---------|-------------|-----|
| API won't start — `JWT_SECRET must be set` | Missing env var | Set `JWT_SECRET` in `.env` (min 32 bytes) |
| Worker logs `Error connecting to Kafka` | Kafka not ready | Wait for healthcheck; check `docker compose ps` |
| Kafka listener error `localhost:9092 UNKNOWN_HOST` | Wrong advertised listener | Container is using the EXTERNAL listener; ensure `KAFKA_BROKERS=kafka:9092` (not `localhost`) |
| Mailpit shows no email | Worker not consuming | `docker compose logs worker` — check for exceptions; verify `SPRING_PROFILES_ACTIVE=worker` |
| Worker not consuming — stays at offset 0 | Group offset committed before topic existed | Delete group: `kafka-consumer-groups --bootstrap-server kafka:9092 --group email-service --delete` |
| API returns `503 Service Unavailable` | Redis is down or unreachable | `docker compose restart redis`; check `REDIS_URL` includes the correct password |
| `DuplicateKeyException` at startup | Duplicate emails already in Mongo | Migration runner logs the offending emails; resolve manually then restart |
