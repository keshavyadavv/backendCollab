# Local STS Run

This project is now set up to support both:

- local Spring Boot runs from STS
- Docker Compose runs for the full stack

## Local defaults

The root `.env` is local-first and is used by Spring Boot when you run services from STS.

It assumes:

- MySQL is available at `localhost:3307`
- Redis is available at `localhost:6380`
- Eureka is available at `http://localhost:8760/eureka/`
- Frontend is available at `http://localhost:5173`
- API Gateway is available at `http://localhost:8091`

## Recommended local run order

1. `serviceregistry`
2. `auth-service`
3. `project-service`
4. `editor-service`
5. `notification-service`
6. `collab-service`
7. `versionservice`
8. `executionservice`
9. `comment-service`
10. `api-gateway`
11. frontend with `npm run dev`

## Shared infrastructure option

If you want MySQL and Redis from Docker while the Java services run in STS:

```powershell
docker compose up -d mysql redis
```

Those will be reachable locally as:

- MySQL: `localhost:3307`
- Redis: `localhost:6380`

## Local URLs

- Frontend: `http://localhost:5173`
- Gateway: `http://localhost:8091`
- Eureka: `http://localhost:8760`

## Docker URLs

- Frontend: `http://127.0.0.1:5173`
- Gateway: `http://127.0.0.1:8091`
- Eureka: `http://127.0.0.1:8761`
