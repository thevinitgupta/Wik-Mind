# Frontend Setup

```bash
cd apps/web
pnpm install
pnpm dev
```

Default URLs:

- App: http://localhost:3000
- Backend: http://localhost:8080

Copy `.env.example` to `.env.local` to override them. For local OAuth, register
`http://localhost:8080/login/oauth2/code/google` as the Google redirect URI.

`NEXT_PUBLIC_BASE_URL` and `NEXT_PUBLIC_APP_URL` are build-time values. Changes
require restarting `next build` or rebuilding the Docker image.
