CREATE DATABASE IF NOT EXISTS ally;
USE ally;

CREATE TABLE IF NOT EXISTS transactions (
    id               BIGINT PRIMARY KEY AUTO_INCREMENT,
    type             ENUM('INCOME','EXPENSE') NOT NULL,
    title            VARCHAR(140) NOT NULL,
    category         VARCHAR(60) NOT NULL,
    amount           DECIMAL(12,2) NOT NULL,
    transaction_date DATE NOT NULL,
    note             VARCHAR(500),
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS budgets (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    category      VARCHAR(60) NOT NULL,
    monthly_limit DECIMAL(12,2) NOT NULL,
    month_key     CHAR(7) NOT NULL,
    UNIQUE KEY uq_budget (category, month_key)
);

CREATE TABLE IF NOT EXISTS savings_goals (
    id                   BIGINT PRIMARY KEY AUTO_INCREMENT,
    name                 VARCHAR(140) NOT NULL,
    target_amount        DECIMAL(12,2) NOT NULL,
    saved_amount         DECIMAL(12,2) DEFAULT 0,
    deadline             DATE NULL,
    product_url          VARCHAR(1000),
    monthly_contribution DECIMAL(12,2) DEFAULT 0,
    created_at           TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS groups_finance (
    id      BIGINT PRIMARY KEY AUTO_INCREMENT,
    name    VARCHAR(140) NOT NULL,
    purpose VARCHAR(80)
);

CREATE TABLE IF NOT EXISTS group_members (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    group_id    BIGINT NOT NULL,
    member_name VARCHAR(100) NOT NULL,
    FOREIGN KEY (group_id) REFERENCES groups_finance(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS group_expenses (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    group_id     BIGINT NOT NULL,
    description  VARCHAR(140) NOT NULL,
    paid_by      VARCHAR(100) NOT NULL,
    amount       DECIMAL(12,2) NOT NULL,
    expense_date DATE NOT NULL,
    FOREIGN KEY (group_id) REFERENCES groups_finance(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS lending_records (
    id               BIGINT PRIMARY KEY AUTO_INCREMENT,
    person_name      VARCHAR(100) NOT NULL,
    direction        ENUM('LENT','BORROWED') NOT NULL,
    amount           DECIMAL(12,2) NOT NULL,
    remaining_amount DECIMAL(12,2) NOT NULL,
    due_date         DATE,
    status           ENUM('PENDING','SETTLED') DEFAULT 'PENDING',
    note             VARCHAR(500)
);

CREATE TABLE IF NOT EXISTS subscriptions (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    name          VARCHAR(140) NOT NULL,
    amount        DECIMAL(12,2) NOT NULL,
    billing_cycle ENUM('WEEKLY','MONTHLY','YEARLY') DEFAULT 'MONTHLY',
    renewal_date  DATE,
    category      VARCHAR(60),
    active        BOOLEAN DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS payment_reminders (
    id       BIGINT PRIMARY KEY AUTO_INCREMENT,
    title    VARCHAR(140) NOT NULL,
    amount   DECIMAL(12,2),
    due_date DATE NOT NULL,
    status   ENUM('UPCOMING','PAID','OVERDUE') DEFAULT 'UPCOMING',
    note     VARCHAR(500),
    repeat_monthly BOOLEAN DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS savings_challenges (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    title          VARCHAR(140) NOT NULL,
    target_amount  DECIMAL(12,2) DEFAULT 0,
    current_amount DECIMAL(12,2) DEFAULT 0,
    start_date     DATE,
    end_date       DATE,
    status         ENUM('ACTIVE','COMPLETED','PAUSED') DEFAULT 'ACTIVE'
);

CREATE TABLE IF NOT EXISTS goal_contributions (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    goal_id        BIGINT NOT NULL,
    amount         DECIMAL(12,2) NOT NULL,
    contributed_on DATE NOT NULL,
    FOREIGN KEY (goal_id) REFERENCES savings_goals(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS group_payments (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    group_id    BIGINT NOT NULL,
    from_member VARCHAR(100) NOT NULL,
    to_member   VARCHAR(100) NOT NULL,
    amount      DECIMAL(12,2) NOT NULL,
    paid_on     DATE NOT NULL,
    FOREIGN KEY (group_id) REFERENCES groups_finance(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS users (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    name          VARCHAR(80)  NOT NULL,
    email         VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
