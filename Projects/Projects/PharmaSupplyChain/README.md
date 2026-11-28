# PS007 - Apothecary Express (PharmaSupplyChain)

Apothecary Express is an e-pharmaceutical supply-chain and order-fulfillment platform built with Spring Boot microservices, Eureka discovery, Spring Cloud Gateway, PostgreSQL, and a vanilla HTML/CSS/JS frontend.

## Architecture

```text
Browser (:3000)
    |
API Gateway (:8080)
    |
Eureka (:8761) ---- User Service (:8081) ------ PostgreSQL (:5432)
                \-- Medicine Service (:8082) --/
                \-- Order Service (:8083) ----- Medicine Service (internal token)
```

All client requests go through the API Gateway (`http://localhost:8080`).

## Services and Ports

| Component | Port | Responsibility |
| --- | ---: | --- |
| Frontend (Nginx) | 3000 | Catalog, cart, checkout, customer profile/orders, admin console |
| API Gateway | 8080 | WebFlux reverse proxy, CORS, Eureka routing |
| User Service | 8081 | Registration, BCrypt login, JWT issuance, profile & user CRUD |
| Medicine Service | 8082 | Catalog CRUD, search/filter, atomic stock reduce/restore |
| Order Service | 8083 | Order CRUD, ownership checks, status updates, stock compensation |
| Eureka Server | 8761 | Service registry and discovery |
| PostgreSQL 16 | 5432 | Persistent users, medicines, and orders |

## Configuration

Copy `.env.example` to `.env` and fill in your secrets:

```powershell
Copy-Item .env.example .env
```

Required variables:

- `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`
- `JWT_SECRET` (at least 32 characters for HS256)
- `INTERNAL_SERVICE_TOKEN` (shared only between `order-service` and `medicine-service`)
- `EUREKA_URL`, `MEDICINE_SERVICE_URL`, `FRONTEND_ORIGIN`
- `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` (optional initial admin setup)

## Running with Docker Compose

```powershell
docker compose config
docker compose build
docker compose up -d
docker compose ps
```

Check Eureka at `http://localhost:8761` and the frontend at `http://localhost:3000`.

## JWT & CRUD API Reference

Send `Authorization: Bearer <jwt>` on protected endpoints.

### Authentication & Profile (`user-service`)

- `POST /auth/register` or `POST /users` — public customer registration (`CUSTOMER` role enforced)
- `POST /auth/login` or `POST /users/login` — public login; returns JWT `token`, `tokenType`, `expiresInSeconds`, `userId`, `name`, `email`, `role`
- `GET /auth/me` or `GET /users/me` — authenticated user's own profile
- `PUT /auth/me` or `PUT /users/me` — update own `name`, `email`, and optional `password`
- `DELETE /auth/me` — delete own account

### Users (`user-service`, `ADMIN` only)

- `GET /users` — list all users
- `GET /users/{id}` — get user by ID
- `PUT /users/{id}` — update user (`name`, `email`, optional `password`, optional `role`)
- `DELETE /users/{id}` — delete user

### Medicines (`medicine-service`)

- `GET /medicines` — public catalog (supports optional `?search=...&category=...`)
- `GET /medicines/{id}` — public medicine details
- `POST /medicines` — `ADMIN` only
- `PUT /medicines/{id}` — `ADMIN` only
- `DELETE /medicines/{id}` — `ADMIN` only
- `POST /medicines/{id}/stock/reduce?quantity=N` — internal (`X-Internal-Service-Token`)
- `POST /medicines/{id}/stock/restore?quantity=N` — internal (`X-Internal-Service-Token`)

### Orders (`order-service`)

- `POST /orders` — authenticated `CUSTOMER` or `ADMIN` (`{"medicineId": 1, "quantity": 2}`; uses JWT `userId`)
- `GET /orders/my` — authenticated user's own orders
- `GET /orders/{id}` — order owner or `ADMIN`
- `GET /orders/user/{userId}` — order owner or `ADMIN`
- `GET /orders` — `ADMIN` only
- `PUT /orders/{id}/status` — `ADMIN` only (`PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPED`, `DELIVERED`, `CANCELLED`)
- `PUT /orders/{id}/cancel` (or `POST`) — owner or `ADMIN` (cancels `PENDING`/`CONFIRMED` orders and restores stock)
- `DELETE /orders/{id}` — `ADMIN` only

## Testing

Run the unit and JWT/CRUD integration tests across all services:

```powershell
Push-Location user-service; .\mvnw.cmd test; Pop-Location
Push-Location medicine-service; .\mvnw.cmd test; Pop-Location
Push-Location user-service; .\mvnw.cmd -f ..\order-service\pom.xml test; Pop-Location
Push-Location user-service; .\mvnw.cmd -f ..\api-gateway\pom.xml test; Pop-Location
Push-Location user-service; .\mvnw.cmd -f ..\eureka-server\pom.xml test; Pop-Location
```

A ready-to-import Postman collection is available at `Projects/postman/collections/PharmaSupplyChain.postman_collection.json`.
