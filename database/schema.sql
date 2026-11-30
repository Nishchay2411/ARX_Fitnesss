-- ============================================================
-- ARX GYM MANAGER - MySQL Database Schema
-- Version: 1.0
-- Database: arx_gym_manager
-- ============================================================

CREATE DATABASE IF NOT EXISTS arx_gym_manager
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE arx_gym_manager;

-- ============================================================
-- TABLE: admins
-- ============================================================
CREATE TABLE IF NOT EXISTS admins (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  username        VARCHAR(100)  NOT NULL UNIQUE,
  email           VARCHAR(255)  NOT NULL UNIQUE,
  password_hash   VARCHAR(255)  NOT NULL,
  display_name    VARCHAR(150)  NOT NULL,
  is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
  created_by      BIGINT        NULL,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_admin_created_by FOREIGN KEY (created_by) REFERENCES admins(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: login_attempts  (brute-force lockout)
-- ============================================================
CREATE TABLE IF NOT EXISTS login_attempts (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  email           VARCHAR(255)  NOT NULL,
  attempted_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  success         BOOLEAN       NOT NULL DEFAULT FALSE,
  ip_address      VARCHAR(50)   NULL,
  INDEX idx_login_email_time (email, attempted_at)
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: password_reset_tokens
-- ============================================================
CREATE TABLE IF NOT EXISTS password_reset_tokens (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  admin_id        BIGINT        NOT NULL,
  token           VARCHAR(255)  NOT NULL UNIQUE,
  expires_at      DATETIME      NOT NULL,
  used            BOOLEAN       NOT NULL DEFAULT FALSE,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_prt_admin FOREIGN KEY (admin_id) REFERENCES admins(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: membership_plans
-- ============================================================
CREATE TABLE IF NOT EXISTS membership_plans (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  name            VARCHAR(150)  NOT NULL,
  duration_months INT           NULL     COMMENT 'NULL = custom duration',
  duration_days   INT           NULL     COMMENT 'Used for custom plans (overrides months)',
  price           DECIMAL(10,2) NOT NULL,
  description     TEXT          NULL,
  is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
  is_custom       BOOLEAN       NOT NULL DEFAULT FALSE,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: members
-- ============================================================
CREATE TABLE IF NOT EXISTS members (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  full_name       VARCHAR(200)  NOT NULL,
  mobile_number   VARCHAR(15)   NOT NULL,
  gender          VARCHAR(20)   NOT NULL CHECK (gender IN ('Male','Female','Other')),
  joining_date    DATE          NOT NULL,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_member_name    (full_name),
  INDEX idx_member_mobile  (mobile_number)
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: memberships
-- ============================================================
CREATE TABLE IF NOT EXISTS memberships (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  member_id       BIGINT        NOT NULL,
  plan_id         BIGINT        NULL     COMMENT 'NULL if plan was deleted (historical)',
  plan_name       VARCHAR(150)  NOT NULL COMMENT 'Snapshot at time of creation',
  plan_price      DECIMAL(10,2) NOT NULL COMMENT 'Snapshot at time of creation',
  start_date      DATE          NOT NULL,
  expiry_date     DATE          NOT NULL,
  status          VARCHAR(30)   NOT NULL DEFAULT 'Active' CHECK (status IN ('Active','Expiring Soon','Expired','Frozen','Cancelled')),
  freeze_start    DATE          NULL,
  freeze_end      DATE          NULL,
  freeze_days     INT           NOT NULL DEFAULT 0,
  cancelled_at    DATETIME      NULL,
  cancellation_note TEXT        NULL,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_membership_member FOREIGN KEY (member_id) REFERENCES members(id) ON DELETE CASCADE,
  CONSTRAINT fk_membership_plan   FOREIGN KEY (plan_id)   REFERENCES membership_plans(id) ON DELETE SET NULL,
  INDEX idx_membership_member   (member_id),
  INDEX idx_membership_status   (status),
  INDEX idx_membership_expiry   (expiry_date)
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: payments
-- ============================================================
CREATE TABLE IF NOT EXISTS payments (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  member_id       BIGINT        NOT NULL,
  membership_id   BIGINT        NOT NULL,
  amount          DECIMAL(10,2) NOT NULL,
  payment_date    DATE          NOT NULL,
  payment_method  VARCHAR(20)   NOT NULL CHECK (payment_method IN ('Cash','UPI')),
  payment_type    VARCHAR(30)   NOT NULL CHECK (payment_type IN ('New Membership','Renewal')),
  notes           TEXT          NULL,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_payment_member     FOREIGN KEY (member_id)     REFERENCES members(id)     ON DELETE CASCADE,
  CONSTRAINT fk_payment_membership FOREIGN KEY (membership_id) REFERENCES memberships(id) ON DELETE CASCADE,
  INDEX idx_payment_member   (member_id),
  INDEX idx_payment_date     (payment_date)
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: expense_categories
-- ============================================================
CREATE TABLE IF NOT EXISTS expense_categories (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  name            VARCHAR(150)  NOT NULL UNIQUE,
  is_default      BOOLEAN       NOT NULL DEFAULT FALSE,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: expenses
-- ============================================================
CREATE TABLE IF NOT EXISTS expenses (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  title           VARCHAR(255)  NOT NULL,
  category_id     BIGINT        NULL,
  category_name   VARCHAR(150)  NOT NULL COMMENT 'Snapshot',
  amount          DECIMAL(10,2) NOT NULL,
  expense_date    DATE          NOT NULL,
  description     TEXT          NULL,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_expense_category FOREIGN KEY (category_id) REFERENCES expense_categories(id) ON DELETE SET NULL,
  INDEX idx_expense_date     (expense_date),
  INDEX idx_expense_category (category_id)
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: notifications
-- ============================================================
CREATE TABLE IF NOT EXISTS notifications (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  type            VARCHAR(100)  NOT NULL,
  title           VARCHAR(255)  NOT NULL,
  message         TEXT          NOT NULL,
  member_id       BIGINT        NULL,
  is_read         BOOLEAN       NOT NULL DEFAULT FALSE,
  whatsapp_sent   BOOLEAN       NOT NULL DEFAULT FALSE,
  whatsapp_status VARCHAR(50)   NULL,
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_notification_member FOREIGN KEY (member_id) REFERENCES members(id) ON DELETE SET NULL,
  INDEX idx_notification_read    (is_read),
  INDEX idx_notification_created (created_at)
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: activity_logs
-- ============================================================
CREATE TABLE IF NOT EXISTS activity_logs (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  action          VARCHAR(255)  NOT NULL,
  entity_type     VARCHAR(100)  NULL,
  entity_id       BIGINT        NULL,
  details         TEXT          NULL,
  admin_identity  VARCHAR(255)  NULL,
  performed_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_activity_time   (performed_at),
  INDEX idx_activity_entity (entity_type, entity_id)
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: database_backups
-- ============================================================
CREATE TABLE IF NOT EXISTS database_backups (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  filename        VARCHAR(255)  NOT NULL,
  file_size       BIGINT        NULL,
  backup_type     VARCHAR(20)   NOT NULL DEFAULT 'Manual' CHECK (backup_type IN ('Manual','Automatic')),
  status          VARCHAR(20)   NOT NULL DEFAULT 'Completed' CHECK (status IN ('Completed','Failed','In Progress')),
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- ============================================================
-- TABLE: application_settings
-- ============================================================
CREATE TABLE IF NOT EXISTS application_settings (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  setting_key     VARCHAR(100)  NOT NULL UNIQUE,
  setting_value   TEXT          NULL,
  description     VARCHAR(255)  NULL,
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- Seed data (default admin, plans, categories, settings) is created automatically
-- by the backend (DataInitializer) on first start. Nothing to insert here.
