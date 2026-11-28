# Apothecary Express (PharmaSupplyChain)

An e-pharmaceutical supply-chain and order-fulfillment platform built with Spring Boot microservices, Eureka service discovery, Spring Cloud Gateway, PostgreSQL, JWT authentication with role-based access control, and a responsive web frontend.

---

## Repository Structure

```text
.
├── Projects/
│   ├── Projects/
│   │   └── PharmaSupplyChain/
│   │       ├── api-gateway/          # Spring Cloud Gateway (WebFlux) on :8080
│   │       ├── eureka-server/        # Netflix Eureka Discovery Server on :8761
│   │       ├── user-service/         # Registration, BCrypt, JWT issuance, Profile & User CRUD on :8081
│   │       ├── medicine-service/     # Medicine catalog CRUD, search, atomic stock updates on :8082
│   │       ├── order-service/        # Order CRUD, ownership checks, stock compensation on :8083
│   │       ├── frontend/             # Nginx static frontend (HTML, CSS, Vanilla JS) on :3000
│   │       ├── database/migrations/  # PostgreSQL baseline schema (V1__initial_schema.sql)
│   │       ├── docker-compose.yml
│   │       ├── docker-compose.production.yml
│   │       └── .env.example
│   └── postman/
│       └── collections/
│           └── PharmaSupplyChain.postman_collection.json
└── README.md
```

---

## System Architecture

```text
Browser (:3000)
    |
    v
API Gateway (:8080)  <--->  Eureka Discovery (:8761)
    |
    +---> User Service (:8081)      ---> PostgreSQL (:5432)
    +---> Medicine Service (:8082)  ---> PostgreSQL (:5432)
    +---> Order Service (:8083)     ---> PostgreSQL (:5432)
                 |
                 +--- (X-Internal-Service-Token) ---> Medicine Service (:8082)
```

All browser and Postman requests route through the **API Gateway** (`http://localhost:8080`). Internal stock adjustments between `order-service` and `medicine-service` are protected by a shared `X-Internal-Service-Token` header.

---

## Tech Stack & Ports

| Component | Technology | Port |
| --- | --- | ---: |
| Frontend | Semantic HTML, CSS, Vanilla JS, Nginx | `3000` |
| API Gateway | Spring Boot 4.1.1, Spring Cloud Gateway WebFlux | `8080` |
| User Service | Spring Boot, Spring Security, JJWT 0.12.6, BCrypt, JPA | `8081` |
| Medicine Service | Spring Boot, Spring Security, JJWT 0.12.6, JPA | `8082` |
| Order Service | Spring Boot, Spring Security, JJWT 0.12.6, RestClient, JPA | `8083` |
| Service Discovery | Spring Cloud Netflix Eureka Server | `8761` |
| Database | PostgreSQL 16 (H2 in-memory for automated tests) | `5432` |

---

## Quick Start (Docker Compose)

1. Navigate to the project folder and create your `.env` file:
   ```powershell
   cd Projects\Projects\PharmaSupplyChain
   Copy-Item .env.example .env
   ```
2. Edit `.env` with your local PostgreSQL password, a `JWT_SECRET` (minimum 32 characters), `INTERNAL_SERVICE_TOKEN`, and optional initial admin credentials (`BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD`).
3. Start all services:
   ```powershell
   docker compose config
   docker compose build
   docker compose up -d
   docker compose ps
   ```
4. Access the application:
   - **Web Frontend**: `http://localhost:3000`
   - **API Gateway**: `http://localhost:8080`
   - **Eureka Dashboard**: `http://localhost:8761`

---

## JWT Authentication & CRUD API Reference

Protected routes require `Authorization: Bearer <jwt>` in the request header.

### 1. Authentication & Profile (`user-service`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/auth/register` or `/users` | Public | Register a new customer (`CUSTOMER` role enforced) |
| `POST` | `/auth/login` or `/users/login` | Public | Authenticate and receive JWT `token`, `userId`, `name`, `email`, `role` |
| `GET` | `/auth/me` or `/users/me` | Authenticated | View current logged-in user profile |
| `PUT` | `/auth/me` or `/users/me` | Authenticated | Update own `name`, `email`, and optional `password` |
| `DELETE` | `/auth/me` | Authenticated | Delete own account |

### 2. User Management (`user-service`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/users` | `ADMIN` | List all registered users |
| `GET` | `/users/{id}` | `ADMIN` | Get user details by ID |
| `PUT` | `/users/{id}` | `ADMIN` | Update user details, optional password, and role (`CUSTOMER` / `ADMIN`) |
| `DELETE` | `/users/{id}` | `ADMIN` | Delete a user by ID |

### 3. Medicine Catalog (`medicine-service`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/medicines` | Public | List medicines (supports optional `?search=...&category=...`) |
| `GET` | `/medicines/{id}` | Public | Get single medicine details |
| `POST` | `/medicines` | `ADMIN` | Add a new medicine to the catalog |
| `PUT` | `/medicines/{id}` | `ADMIN` | Update an existing medicine |
| `DELETE` | `/medicines/{id}` | `ADMIN` | Remove a medicine from the catalog |
| `POST` | `/medicines/{id}/stock/reduce?quantity=N` | Internal | Atomic stock decrement (`X-Internal-Service-Token`) |
| `POST` | `/medicines/{id}/stock/restore?quantity=N` | Internal | Atomic stock restore (`X-Internal-Service-Token`) |

### 4. Orders (`order-service`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/orders` | `CUSTOMER` / `ADMIN` | Place order (`{"medicineId": 1, "quantity": 2}`); uses JWT `userId` |
| `GET` | `/orders/my` | `CUSTOMER` / `ADMIN` | List the logged-in user's orders |
| `GET` | `/orders/{id}` | Owner or `ADMIN` | Get a specific order |
| `GET` | `/orders/user/{userId}` | Owner or `ADMIN` | List orders for a specific user |
| `GET` | `/orders` | `ADMIN` | List all orders |
| `PUT` | `/orders/{id}/status` | `ADMIN` | Update order status (`PENDING`, `CONFIRMED`, `PROCESSING`, `SHIPPED`, `DELIVERED`, `CANCELLED`) |
| `PUT` / `POST` | `/orders/{id}/cancel` | Owner or `ADMIN` | Cancel `PENDING`/`CONFIRMED` order and restore medicine stock |
| `DELETE` | `/orders/{id}` | `ADMIN` | Delete an order |

---

## Testing with Postman

Import the ready-to-use collection from:

`Projects/postman/collections/PharmaSupplyChain.postman_collection.json`

The login requests include test scripts that automatically store `jwtToken`, `adminToken`, `userId`, `medicineId`, and `orderId` into collection variables so all protected CRUD requests can be run sequentially.

---

## Running Automated Tests

From `Projects/Projects/PharmaSupplyChain`:

```powershell
Push-Location user-service; .\mvnw.cmd test; Pop-Location
Push-Location medicine-service; .\mvnw.cmd test; Pop-Location
Push-Location user-service; .\mvnw.cmd -f ..\order-service\pom.xml test; Pop-Location
Push-Location user-service; .\mvnw.cmd -f ..\api-gateway\pom.xml test; Pop-Location
Push-Location user-service; .\mvnw.cmd -f ..\eureka-server\pom.xml test; Pop-Location
```

### Automated Test Coverage

- **User Service** (`UserJwtCrudIntegrationTest`, `DemoApplicationTests`): Customer registration, duplicate-email `409` handling, BCrypt login + JWT issuance, `/auth/me` profile read/update, `401`/`403` role enforcement, and admin user CRUD (`GET`, `PUT`, `DELETE`).
- **Medicine Service** (`MedicineJwtCrudIntegrationTest`, `MedicineServiceTest`, `MedicineServiceApplicationTests`): Public catalog read/search, admin JWT medicine CRUD, `401`/`403` guard checks, and internal-token atomic stock reduction and restoration.
- **Order Service** (`OrderJwtCrudIntegrationTest`): JWT-authenticated order creation with stock reduction, `/orders/my` and `/orders/{id}` ownership checks, admin status updates, order cancellation with stock restoration, and admin order deletion.
