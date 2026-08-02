# Docker Deployment

## Stack

This project now has a single Docker Compose stack for:

- `frontend`
- `api-gateway`
- `serviceregistry`
- `auth-service`
- `project-service`
- `editor-service`
- `collab-service`
- `versionservice`
- `executionservice`
- `comment-service`
- `notification-service`
- `mysql`
- `redis`

## Files added

- `docker-compose.yml`
- `.env.docker.example`
- `docker/mysql/init/01-create-databases.sql`
- backend `Dockerfile` for each service
- frontend `Dockerfile` and `nginx.conf`

## First-time setup

1. Keep the root `.env` for local STS-friendly values.
2. Fill in required secrets there:
   - `JWT_SECRET`
   - `JWTSCRET`
   - `GITHUB_CLIENT_SECRET`
   - `MAIL_USERNAME`
   - `MAIL_PASSWORD`
   - any Google or Razorpay keys you use
3. Docker Compose overrides Docker-only runtime hostnames itself, so the same repo can run from Docker and from STS without swapping files.

## GitHub App settings

For local Docker, use:

- Homepage URL: `http://127.0.0.1:5173`
- Callback URL: `http://127.0.0.1:8091/login/oauth2/code/github`

Your frontend receives the JWT on:

- `http://127.0.0.1:5173/oauth/callback`

## Run

```powershell
docker compose up --build
```

To run in background:

```powershell
docker compose up --build -d
```

To stop:

```powershell
docker compose down
```

To stop and remove data volumes:

```powershell
docker compose down -v
```

## Public URLs

- Frontend: `http://127.0.0.1:5173`
- API Gateway: `http://127.0.0.1:8091`
- Eureka: `http://127.0.0.1:8761`

## Notes

- MySQL databases are created automatically from `docker/mysql/init/01-create-databases.sql`.
- Redis is included for `executionservice`.
- Internal service communication now uses Docker service names instead of `localhost`.
- The root `.env` is local-first for STS runs. Docker Compose explicitly overrides Docker-only values such as Eureka and frontend callback hostnames.
- If OAuth fails, verify that the GitHub App callback still matches `http://127.0.0.1:8091/login/oauth2/code/github`.
- `http://localhost:8091` may fail on some Windows Docker setups because `localhost` resolves through IPv6 first. `127.0.0.1` is the safer local entrypoint.
