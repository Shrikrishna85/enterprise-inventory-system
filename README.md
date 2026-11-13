# Enterprise Inventory & Order Tracking System

A Java 17 and Spring Boot web application for managing products, categories, staff accounts, inventory levels, and customer orders. The browser UI is served by the application; the API and UI use the same-origin session.

## Requirements

- JDK 17
- Maven 3.8+
- MySQL 8+

## Setup

1. Create the schema and sample data:

   ```powershell
   cmd /c "mysql -u root -p < sql\schema.sql"
   ```

2. Set database credentials in PowerShell (omit the password assignment if your local MySQL root account has no password):

   ```powershell
   $env:DB_USERNAME = "root"
   $env:DB_PASSWORD = "your-local-mysql-password"
   ```

   The application also accepts `DB_URL` and `PORT`. For HTTPS deployments, set `SESSION_COOKIE_SECURE=true` behind a correctly configured TLS proxy.

3. Start the application from this directory:

   ```powershell
   mvn spring-boot:run
   ```

4. Open [http://localhost:8080/api/](http://localhost:8080/api/).

The database script inserts demo accounts. The default credentials are `admin` / `admin123` and `staff1` / `admin123`. Change or remove these accounts before exposing the application outside a trusted local environment.

To build the executable WAR:

```powershell
mvn clean package
java -jar target\inventory-system.war
```

## Included features

- Session login/logout with BCrypt password verification and CSRF protection for state-changing API requests.
- Admin and staff roles; staff can view products and manage their own orders, while administrative product, category, user, and reporting actions are restricted to admins.
- Product and category CRUD, search, stock alerts, inventory CSV export, and stock-adjustment audit records.
- Order creation with server-calculated prices/totals, locked stock checks, transactional inventory updates, and inventory restoration when orders are cancelled.
- Revenue, order-status, top-product, category-revenue, and staff-performance reports.

## API

The REST API is available under `/api`. Authenticate at `POST /api/auth/login`; the returned CSRF token is sent automatically by the included UI in the `X-CSRF-TOKEN` header for write requests.

The schema and demo data are in [`sql/schema.sql`](sql/schema.sql). Spring Boot database settings are read from environment variables and are defined in [`src/main/resources/application.properties`](src/main/resources/application.properties).
