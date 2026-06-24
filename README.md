# E-commerce Backend — Spring Boot + PostgreSQL + Redis

A scalable e-commerce backend demonstrating JWT authentication, role-based
authorization, Redis caching for latency reduction, and database indexing
for query optimization.

## Tech Stack
- Java 17, Spring Boot 3.2
- PostgreSQL (primary database)
- Redis (caching layer)
- Spring Security + JWT
- Maven

## What's included in this starter
- **Entities**: User, Category, Product, CartItem, Order, OrderItem
- **Auth module**: signup, login, JWT token generation/validation
- **Product module**: full CRUD, pagination, category filter, search, Redis caching
- **Category module**: basic CRUD
- **Cart module**: add/update/remove items, stock-aware, scoped to the logged-in user
- **Order module**: cart → order conversion with pessimistic-lock stock decrement,
  order history, admin status updates
- **Payment module**: mock gateway simulating a real Razorpay/Stripe-style
  create-order → checkout → HMAC signature verification flow, no external
  account needed
- **Email module**: async order confirmation emails via Gmail SMTP, triggered
  on successful payment
- **Security**: stateless JWT auth, role-based access (CUSTOMER vs ADMIN)
- **Global exception handling**: clean JSON error responses
- **Indexes**: on `users.email`, `products.category_id`, `orders(user_id, status)`,
  `order_items(order_id, product_id)`
- **Concurrency safety**: `@Version` field on Product (optimistic locking) +
  `findByIdForUpdate` pessimistic lock used in `OrderService.placeOrder()` to
  prevent two simultaneous orders from overselling the same product

## Cart & Order API reference

All cart/order endpoints require `Authorization: Bearer <token>`.

```
GET    /api/cart                    - view current user's cart
POST   /api/cart                    - add item { productId, quantity }
PUT    /api/cart/{cartItemId}       - update quantity { quantity }
DELETE /api/cart/{cartItemId}       - remove one item
DELETE /api/cart                    - clear entire cart

POST   /api/orders                  - place order from current cart
GET    /api/orders                  - paginated list of my orders
GET    /api/orders/{id}             - get one of my orders

GET    /api/admin/orders            - (ADMIN) all orders, paginated
PUT    /api/admin/orders/{id}/status - (ADMIN) { status: "SHIPPED" }
```

## Not yet built (optional next steps)
- Admin dashboard analytics endpoints
- Refund handling for cancelled orders
- Swapping `MockPaymentGateway` for a real provider (Razorpay/Stripe) if this
  ever needs to take real payments — `PaymentService`'s public methods are
  already shaped to make that a drop-in change

## Payment (mock gateway) and Email setup

Payment doesn't need any external account or API keys — it's a self-contained
mock gateway (`MockPaymentGateway.java`) that reproduces the same
create-order → checkout → verify-signature flow a real Razorpay/Stripe
integration uses, without calling any external service or moving real money.
Swap `MockPaymentGateway` for the real SDK later without changing
`PaymentService`'s public methods if you ever want to go live.

Email still needs your own free Gmail credentials to send real confirmation
emails.

### Gmail SMTP setup (for real confirmation emails)
1. Enable 2-Step Verification on your Gmail account
2. Go to myaccount.google.com/apppasswords
3. Generate an App Password (16 characters) — use this, not your normal password

### Set environment variables before running the app
Instead of hardcoding secrets in `application.yml`, set these as environment
variables (IntelliJ: Run → Edit Configurations → Environment Variables):

```
GMAIL_USERNAME=youremail@gmail.com
GMAIL_APP_PASSWORD=your16characterapppassword
```

Or export them in your terminal before running `mvn spring-boot:run`:
```bash
export GMAIL_USERNAME=youremail@gmail.com
export GMAIL_APP_PASSWORD=your16characterapppassword
```

If you skip this entirely, the app still runs - emails will just fail
silently (logged, not thrown) since `EmailService` never lets a failed send
break the order/payment flow.

### Payment & email API reference

```
POST /api/payments/create/{orderId}          - creates a mock gateway order,
                                                 returns { razorpayOrderId,
                                                 razorpayKeyId, amountInPaise,
                                                 currency, orderId }
POST /api/payments/simulate-checkout/{id}     - demo-only: stands in for the
                                                 real payment widget, returns
                                                 a generated payment id + HMAC
                                                 signature
POST /api/payments/verify                     - { razorpayOrderId,
                                                 razorpayPaymentId,
                                                 razorpaySignature } - verifies
                                                 the signature, marks the order
                                                 CONFIRMED, and triggers the
                                                 async confirmation email
```

**Concurrency + payment note:** stock is decremented when the order is
*placed* (`POST /api/orders`), not when payment is verified. This keeps the
pessimistic-lock stock logic in one place (`OrderService`). If a payment is
abandoned or fails, the order stays in `PENDING` — a good place to add a
scheduled job that releases stock for orders pending too long, if you want
to extend this further.

## How to run

### 1. Start PostgreSQL + Redis
From the project root (where `docker-compose.yml` is):
```bash
docker-compose up -d
docker ps   # confirm both containers are running
```

### 2. Run the Spring Boot app
Open this folder in IntelliJ IDEA, let Maven download dependencies, then run
`EcommerceBackendApplication.java`.

Or from terminal (if Maven is installed locally):
```bash
mvn spring-boot:run
```

App starts on `http://localhost:8080`

### 3. Test it
Swagger UI: `http://localhost:8080/swagger-ui.html`

## Sample API calls (Postman / curl)

**Signup**
```
POST /api/auth/signup
{
  "name": "Test User",
  "email": "test@example.com",
  "password": "password123"
}
```

**Login**
```
POST /api/auth/login
{
  "email": "test@example.com",
  "password": "password123"
}
```
Response gives you a `token` — use it as `Authorization: Bearer <token>` for
protected endpoints.

**Create category** (no auth required in this starter — lock down later)
```
POST /api/categories
{ "name": "Electronics" }
```

**Create product**
```
POST /api/products
{
  "name": "Wireless Mouse",
  "description": "Ergonomic wireless mouse",
  "price": 799.00,
  "stockQty": 50,
  "categoryId": 1
}
```

**Get product by ID (cached after first call)**
```
GET /api/products/1
```

## How to prove the Redis cache works
1. Call `GET /api/products/1` — note the response time (DB hit)
2. Call it again — should be noticeably faster (Redis hit)
3. Check Redis directly:
```bash
docker exec -it ecommerce-redis redis-cli
KEYS *
GET "products::1"
```

## How to prove indexing works
```bash
docker exec -it ecommerce-postgres psql -U ecommerce_user -d ecommerce_db
EXPLAIN ANALYZE SELECT * FROM products WHERE category_id = 1;
```
Look for `Index Scan` (good) vs `Seq Scan` (no index used).

## Default admin user
This starter doesn't seed an admin automatically. To create one, sign up
normally then manually update the role in the DB:
```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'test@example.com';
```
