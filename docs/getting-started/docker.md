# Docker Infrastructure

## Infrastructure Location

```
infrastructure/docker
```

## Core Services

| Service | Purpose | Port |
|----------|---------|------|
| PostgreSQL | Metadata Database | 5432 |
| SeaweedFS S3 | Object Storage | 8333 |
| SeaweedFS Master UI | Cluster UI | 9333 |
| SeaweedFS Filer UI | File Browser | 8888 |
| SeaweedFS Admin UI | Administration | 23646 |

## Start Infrastructure

```bash
cd infrastructure/docker
docker compose \
  -f compose.yaml \
  -f compose.storage.yaml \
  -f compose.kafka.yaml \
  -f compose.app.yaml \
  up -d
```

## Verify

```bash
docker ps
```

Copy `.env.example` to `.env` and set the OAuth credentials and non-development passwords before
starting the application services. `compose.app.yaml` includes the service, scalable worker, Ollama,
web UI, and one-shot model initialization. The browser UI is available at
`http://localhost:3000`; the service remains at `http://localhost:8080`.

Expected containers:

- wikmind-postgres
- wikmind-storage
- wikmind service and worker

Verify S3 endpoint:

```bash
curl http://localhost:8333
```

Expected:

```xml
<ListAllMyBucketsResult>...</ListAllMyBucketsResult>
```

Master UI: http://localhost:9333

Filer UI: http://localhost:8888

Admin UI: http://localhost:23646

## OAuth

Configure the Google OAuth redirect URI as:

`http://localhost:8080/login/oauth2/code/google`

`NEXT_PUBLIC_*` values are inlined by Next.js at build time. After changing
`NEXT_PUBLIC_BASE_URL` or `NEXT_PUBLIC_APP_URL`, rebuild the web image (for example,
with `docker compose ... up --build web`).

## Stop

```bash
docker compose down
```

> Avoid `docker compose down -v` unless you intentionally want to delete local data.
