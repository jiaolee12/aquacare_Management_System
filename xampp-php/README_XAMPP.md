# Running AquaCare on XAMPP (Apache + MySQL/MariaDB + PHP)

This folder contains the complete **PHP 8+ & MySQL/MariaDB** backend and SQL database schema so you can host AquaCare directly on **XAMPP** without needing Node.js in production.

## 1. Start XAMPP & Create the Database
1. Open the **XAMPP Control Panel** and start **Apache** and **MySQL**.
2. Open **phpMyAdmin** (`http://localhost/phpmyadmin`).
3. Click **Import** and choose `xampp-php/database/aquacare_mysql.sql` (or download a live backup `.sql` directly inside AquaCare via **Reports -> Download MySQL (.sql)**).
4. Click **Import / Go** — this creates `aquacare_db` and all tables (`users`, `customers`, `orders`, `order_payments`, `inventory`, `expenses`, `notifications`, `shop_state_meta`).

## 2. Build & Copy Files to `htdocs`
1. Build the frontend once from the project root:
   ```bash
   npm run build
   ```
2. Create a folder `C:\xampp\htdocs\aquacare\` (or `/Applications/XAMPP/htdocs/aquacare/` on macOS / `/opt/lampp/htdocs/aquacare/` on Linux).
3. Copy the contents of:
   - `dist/*` -> `htdocs/aquacare/` (`index.html`, `assets/`, etc.)
   - `xampp-php/*` -> `htdocs/aquacare/` (`api/`, `database/`, `.htaccess`)

Final structure inside `htdocs/aquacare/`:
```
aquacare/
  .htaccess
  index.html
  assets/
  api/
    .htaccess
    auth.php
    config.php
    index.php
  database/
    aquacare_mysql.sql
```

## 3. Configure Database Credentials (Optional)
Default settings in `api/config.php` match a standard fresh XAMPP install:
- Host: `127.0.0.1` (Port `3306`)
- Database: `aquacare_db`
- Username: `root`
- Password: *(empty)*

If your XAMPP MySQL `root` user has a password (recommended outside local testing), update `api/config.php` or set `DB_USER` / `DB_PASS` in Apache environment variables.

## 4. Open AquaCare
Visit `http://localhost/aquacare/` in your browser.
On first run, create your **Admin** account in the setup form — it is saved directly in MySQL (`aquacare_db.users`), along with all orders, partial payments, customers, expenses, inventory, and SMS notification logs.
