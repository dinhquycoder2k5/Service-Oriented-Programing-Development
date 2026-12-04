<p align="center">
  <img src="Frontend/assets/logo.png" width="120" alt="FoodHub logo">
</p>

<h1 align="center">FoodHub — Food Ordering Platform</h1>

<p align="center">
  A microservices food-ordering system built with Spring Boot and Spring Cloud,
  with a lightweight vanilla JavaScript storefront and admin panel.
</p>

<p align="center">
  <img alt="Java" src="https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?logo=springboot&logoColor=white">
  <img alt="Spring Cloud" src="https://img.shields.io/badge/Spring%20Cloud-2023.0-6DB33F">
  <img alt="MySQL" src="https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white">
  <img alt="Docker" src="https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white">
  <img alt="License" src="https://img.shields.io/badge/License-MIT-blue">
</p>

## Overview

FoodHub lets a customer browse a menu, build a cart, place an order and pay through
VNPay sandbox. Restaurant, order, payment and delivery work is split into independent
services that register with Eureka and are reached through a single API Gateway.

The project was built for a service-oriented programming course, with the goal of
applying service decomposition, database-per-service, synchronous inter-service
communication and container-based deployment to a realistic domain.

### What it does

| Role | Capabilities |
| --- | --- |
| Customer | Browse restaurants and dishes, search, cart, register/login, checkout, pay with VNPay, track orders |
| Restaurant admin | Create and edit restaurants, manage the menu (add, update, delete dishes) |
| Order admin | Review orders, approve paid orders, cancel orders, follow the delivery status |
| Payment admin | Inspect the transaction log stored by the payment service |
| Delivery | Create delivery tasks, assign drivers, update delivery status; completion is propagated back to the order |

## Architecture

```mermaid
flowchart LR
    UI["Web client<br/>HTML / CSS / JS"] --> GW["API Gateway<br/>:8080"]

    GW --> AUTH["auth-service<br/>:8090"]
    GW --> CUST["customer-service<br/>:8081"]
    GW --> REST["restaurant-service<br/>:8086"]
    GW --> ORDER["order-service<br/>:8088"]
    GW --> PAY["payment-service<br/>:8087"]
    GW --> DELIV["delivery-service<br/>:8085"]

    AUTH -.-> EUREKA["discovery-server<br/>:8761"]
    CUST -.-> EUREKA
    REST -.-> EUREKA
    ORDER -.-> EUREKA
    PAY -.-> EUREKA
    DELIV -.-> EUREKA
    GW -.-> EUREKA

    ORDER -- "OpenFeign" --> REST
    ORDER -- "OpenFeign" --> CUST
    ORDER -- "OpenFeign" --> DELIV
    DELIV -- "OpenFeign" --> ORDER
    PAY -- "OpenFeign" --> ORDER

    AUTH --> DB1[("auth_service")]
    CUST --> DB2[("customer_service")]
    REST --> DB3[("restaurant_service")]
    ORDER --> DB4[("order_service")]
    PAY --> DB5[("payment_service")]
    DELIV --> DB6[("delivery_service")]
```

- **One database per service.** Services never read each other's tables; they call
  each other's HTTP APIs through Feign clients resolved by Eureka.
- **Gateway as the only public entry point.** The browser only talks to port 8080;
  the gateway routes by path prefix and handles CORS.
- **Stateless authentication.** `auth-service` issues JWTs; the client sends
  `Authorization: Bearer <token>` on subsequent requests.

### Services

| Service | Port | Responsibility | Database |
| --- | --- | --- | --- |
| `api-gateway` | 8080 | Routing, CORS, single entry point | — |
| `discovery-server` | 8761 | Eureka service registry | — |
| `auth-service` | 8090 | Registration, login, JWT issuing and validation | `auth_service` |
| `customer-service` | 8081 | Customer profiles and delivery addresses | `customer_service` |
| `restaurant-service` | 8086 | Restaurants, dishes and menus | `restaurant_service` |
| `order-service` | 8088 | Order creation, totals and status workflow | `order_service` |
| `payment-service` | 8087 | VNPay payment links, IPN/return handling, transaction log | `payment_service` |
| `delivery-service` | 8085 | Delivery tasks, driver assignment, delivery status | `delivery_service` |
| `frontend` | 5500 | Storefront and admin pages (static) | — |

### Order lifecycle

```
PENDING ──(VNPay callback)──> PAID ──(admin approves)──> CONFIRMED
   │                                                        │
   └──> CANCELLED                             DELIVERING <──┘
                                                  │
                                            COMPLETED
```

An order can only be approved after it has been paid. Approving an order creates a
delivery task; when the driver marks it as delivered, `delivery-service` calls back
`order-service` so the order is completed.

## Tech stack

| Layer | Technology |
| --- | --- |
| Language | Java 21 |
| Framework | Spring Boot 3.3.13, Spring Cloud 2023.0.1 |
| Service discovery | Netflix Eureka |
| API gateway | Spring Cloud Gateway |
| Inter-service calls | OpenFeign |
| Persistence | Spring Data JPA, Hibernate, MySQL 8.4 |
| Security | Spring Security, JJWT 0.11.5, BCrypt |
| Payment | VNPay sandbox (HMAC-SHA512 signed URLs) |
| Frontend | HTML5, CSS3, vanilla JavaScript (no build step) |
| Deployment | Docker multi-stage builds, Docker Compose |

## Getting started

### Option 1 — Docker Compose (recommended)

Requirements: Docker Desktop with Compose v2.

```bash
cp .env.example .env      # Windows: copy .env.example .env
# put your VNPay sandbox credentials in .env
docker compose up --build
```

| URL | What |
| --- | --- |
| http://localhost:5500 | Storefront and admin pages |
| http://localhost:8080 | API Gateway |
| http://localhost:8761 | Eureka dashboard |

MySQL data is kept in the `mysql-data` volume. Databases are created automatically
on first connection (`createDatabaseIfNotExist=true`) and tables by Hibernate
(`ddl-auto=update`).

### Option 2 — Run services locally

Requirements: JDK 21, Maven 3.9+, MySQL 8 running on `localhost:3306`.

```bash
# 1. Service registry
cd Backend/eureka_server && ./mvnw spring-boot:run

# 2. Gateway and business services, each in its own terminal
cd Backend/gateway           && ./mvnw spring-boot:run
cd Backend/auth_service      && ./mvnw spring-boot:run
cd Backend/customer_service  && ./mvnw spring-boot:run
cd Backend/restaurent_service && ./mvnw spring-boot:run
cd Backend/order_service     && ./mvnw spring-boot:run
cd Backend/payment_service   && ./mvnw spring-boot:run
cd Backend/delivery_service  && ./mvnw spring-boot:run

# 3. Frontend (serve the Frontend folder as web root)
cd Frontend && python -m http.server 5500
```

On Windows use `mvnw.cmd` instead of `./mvnw`. The services default to
`root` / `root` on `localhost:3306`; override with the variables below if your
MySQL setup differs.

### Configuration

All settings have development defaults except the VNPay credentials, which must be
provided through environment variables.

| Variable | Default | Used by |
| --- | --- | --- |
| `DB_HOST` | `localhost` | all services |
| `DB_USERNAME` | `root` | all services |
| `DB_PASSWORD` | `root` | all services |
| `EUREKA_URI` | `http://localhost:8761/eureka/` | all services |
| `JWT_SECRET` | development key | `auth-service` |
| `VNPAY_TMN_CODE` | — (required) | `payment-service` |
| `VNPAY_HASH_SECRET` | — (required) | `payment-service` |
| `VNPAY_URL` | VNPay sandbox URL | `payment-service` |
| `VNPAY_RETURN_URL` | `http://localhost:8080/api/v1/payments/vnpay-return` | `payment-service` |
| `FRONTEND_URL` | `http://localhost:5500` | `payment-service` |
| `MYSQL_ROOT_PASSWORD` | `root` | `docker-compose.yml` |

## API

All routes below are exposed by the gateway on port 8080.

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/auth/register` | Create an account |
| `POST` | `/api/auth/login` | Authenticate and receive a JWT |
| `GET` | `/api/auth/validate` | Validate the bearer token |
| `GET` | `/api/v1/customers` | List customers |
| `POST` | `/api/v1/customers` | Create a customer profile |
| `GET` | `/api/v1/customers/{userId}` | Get a profile |
| `PUT` | `/api/v1/customers/{userId}` | Update a profile |
| `GET` | `/api/v1/customers/{userId}/addresses` | List addresses |
| `POST` | `/api/v1/customers/{userId}/addresses` | Add an address |
| `DELETE` | `/api/v1/customers/addresses/{addressId}` | Delete an address |
| `GET` | `/api/v1/restaurants` | List restaurants |
| `POST` | `/api/v1/restaurants` | Create a restaurant |
| `GET` | `/api/v1/restaurants/{id}` | Get a restaurant |
| `GET` | `/api/v1/restaurants/owner/{ownerId}` | Restaurants owned by a user |
| `PUT` | `/api/v1/restaurants/{id}` | Update a restaurant |
| `GET` | `/api/v1/restaurants/{restaurantId}/menu` | Menu of a restaurant |
| `POST` | `/api/v1/restaurants/{restaurantId}/dishes` | Add a dish |
| `PUT` | `/api/v1/restaurants/dishes/{dishId}` | Update a dish |
| `DELETE` | `/api/v1/restaurants/dishes/{dishId}` | Delete a dish |
| `GET` | `/api/v1/restaurants/dishes/{dishId}` | Get a dish |
| `GET` | `/api/v1/orders` | List all orders (admin) |
| `POST` | `/api/v1/orders` | Create an order |
| `GET` | `/api/v1/orders/{id}` | Get an order |
| `GET` | `/api/v1/orders/user/{userId}` | Orders of a customer |
| `PUT` | `/api/v1/orders/{id}/status?status=PAID` | Update the order status |
| `POST` | `/api/v1/payments/create?orderId=&amount=` | Create a VNPay payment link |
| `GET` | `/api/v1/payments/vnpay-return` | Browser return URL after payment |
| `GET` | `/api/v1/payments/vnpay-ipn` | Server-to-server payment notification |
| `GET` | `/api/v1/payments/all` | Payment transaction log |
| `POST` | `/api/deliveries/create-task?orderId=` | Create a delivery task |
| `GET` | `/api/deliveries` | List delivery tasks |
| `PUT`/`POST` | `/api/deliveries/{id}/status` | Update a delivery status |

## Project structure

```
.
├── Backend
│   ├── eureka_server          # Eureka discovery server
│   ├── gateway                # Spring Cloud Gateway routes
│   ├── auth_service           # Accounts and JWT
│   ├── customer_service       # Profiles and addresses
│   ├── restaurent_service     # Restaurants, dishes, menus
│   ├── order_service          # Orders and status workflow
│   ├── payment_service        # VNPay integration
│   └── delivery_service       # Delivery tasks
├── Frontend
│   ├── index.html             # Storefront
│   ├── auth/                  # Login and registration
│   ├── admin/                 # Admin dashboard
│   ├── customer/ order/ payment/ restaurant/ delivery/
│   ├── js/                    # API client, session, cart
│   └── assets/                # Logo and image placeholder
├── docker-compose.yml
└── .env.example
```

Each service follows the same layering: `controller → service → repository → model`,
with DTOs for request and response bodies and dedicated exception types.

## Known limitations

- The gateway routes traffic but does not verify JWTs; a gateway-level authentication
  filter is the next security step.
- Test coverage is limited to the Spring context-load tests generated with each module.
- VNPay IPN needs a publicly reachable URL, so local testing usually stops at the
  return URL. Use a tunnel when you need the full callback flow.
- The frontend is intentionally dependency-free; a bundler and component structure
  would help as the number of pages grows.

## License

Released under the MIT License. See [LICENSE](LICENSE).
