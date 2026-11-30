# ARX Gym Manager

Private gym administration application for **ARX Fitness**, built with Spring Boot 3, Spring Security (JWT), MySQL 8, and a responsive Black + Gold HTML/CSS/JavaScript frontend.

---

## Prerequisites

- **Java 17+** (tested with Java 21)
- **Maven 3.8+**
- **MySQL 8.0+**

---

## Quick Start

### 1. Database (once)
```bash
mysql -u root -p < database/schema.sql
```
This creates the `arx_gym_manager` database and empty tables. The backend seeds the default admin, plans,
expense categories and settings on first start (the schema is validated, not auto-created, so run this first).

### 2. Configure
```bash
cd backend
copy .env.example .env        # Windows   (Linux/macOS: cp .env.example .env)
```
Edit `backend/.env` and set at least `DB_PASSWORD`. The backend reads `backend/.env` automatically
when you start it from the `backend` folder. Leave `JWT_SECRET` empty for development (a random one is used and
you log in again after each restart); set a long random value for production.

### 3. Run the backend (port 8080, API under `/api`)
```bash
cd backend
mvn spring-boot:run
```
Wait for `Started ArxGymManagerApplication`.

### 4. Run the frontend
```bash
cd frontend
python -m http.server 3000
```
Open http://localhost:3000 and log in.

## Default Login
- Email: `admin@arxfitness.com`  (override with `ADMIN_EMAIL`)
- Password: `Admin@1234`  (override with `ADMIN_PASSWORD`)

The first admin is created only when the `admins` table is empty. Change the password in Settings after login.

## Forgot Password
Use "Forgot password?" on the login page. No email service is configured, so the reset token is printed in the
backend console as `Password reset token generated for ...`. Paste it on the reset page with a new password.
All admins share one password, so a reset updates it for every active admin.

## Troubleshooting
- `Schema-validation: missing table` - run `database/schema.sql` first.
- `Access denied for user` - fix `DB_USERNAME` / `DB_PASSWORD` in `backend/.env`.
- Login page says it cannot connect - backend not running on port 8080, or CORS: set `CORS_ORIGINS=http://localhost:3000`.
- Unicode rupee sign missing in PDF reports - the PDF falls back to "INR" when no system font is found.

---

## WhatsApp Business Cloud API Setup

WhatsApp credentials are **only** read from backend environment variables (`WHATSAPP_ENABLED`, `WHATSAPP_PHONE_NUMBER_ID`, `WHATSAPP_ACCESS_TOKEN`) and are never stored in the database or exposed via the API.

Templates used:
- `arx_membership_activated` (params: member name, plan name, expiry date)
- `arx_membership_renewed` (params: member name, plan name, expiry date)
- `arx_membership_expired` (params: member name, expiry date)
- `arx_expiry_reminder` (params: member name, expiry date)

---

## Backup & Restore

Backups are exported as structured JSON files with SHA-256 checksum verification (no `mysqldump` binary required).
- **Create / Download / Delete / Restore** backups from **System → Database Backup**.
- **Upload & Restore** any `.json` backup file directly from the UI.
- Automatic weekly backups run every **Sunday at 2:00 AM** and follow the configured retention count.
