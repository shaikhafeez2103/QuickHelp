-- =============================================================================
-- QUICK HELP — MYSQL PRODUCTION DATABASE SCHEMA REFERENCE
-- =============================================================================

CREATE DATABASE IF NOT EXISTS quickhelp_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE quickhelp_db;

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    phone VARCHAR(25) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(25) NOT NULL,
    address VARCHAR(500),
    profile_photo_url VARCHAR(300),
    suspended BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_user_email (email),
    INDEX idx_user_role (role)
);

CREATE TABLE IF NOT EXISTS citizen_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    age INT,
    emergency_contact_name VARCHAR(120),
    emergency_contact_phone VARCHAR(30),
    preferred_language VARCHAR(100),
    accessibility_notes VARCHAR(600),
    address VARCHAR(500),
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT fk_citizen_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS assistant_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(150) NOT NULL,
    phone VARCHAR(25) NOT NULL,
    address VARCHAR(500),
    skills VARCHAR(1000),
    experience VARCHAR(1000),
    languages VARCHAR(400),
    availability VARCHAR(300),
    available BOOLEAN NOT NULL DEFAULT TRUE,
    profile_photo_url VARCHAR(300),
    identity_document_path VARCHAR(300),
    verification_status VARCHAR(25) NOT NULL DEFAULT 'PENDING',
    admin_remarks VARCHAR(500),
    average_rating DOUBLE NOT NULL DEFAULT 0.0,
    total_completed_services INT NOT NULL DEFAULT 0,
    total_earnings DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    applied_at DATETIME NOT NULL,
    reviewed_at DATETIME,
    updated_at DATETIME NOT NULL,
    INDEX idx_assistant_status (verification_status),
    CONSTRAINT fk_assistant_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS service_categories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL UNIQUE,
    description VARCHAR(1000) NOT NULL,
    sub_services VARCHAR(1500),
    safety_notice VARCHAR(1000),
    hourly_rate DECIMAL(10,2) NOT NULL DEFAULT 60.00,
    icon_name VARCHAR(60),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS bookings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_code VARCHAR(35) NOT NULL UNIQUE,
    citizen_id BIGINT NOT NULL,
    assistant_id BIGINT,
    service_category_id BIGINT NOT NULL,
    sub_service VARCHAR(200),
    service_description VARCHAR(1500) NOT NULL,
    booking_date DATE NOT NULL,
    booking_time TIME NOT NULL,
    duration_hours INT NOT NULL,
    location VARCHAR(500) NOT NULL,
    instructions VARCHAR(1000),
    hourly_rate DECIMAL(10,2) NOT NULL,
    total_amount DECIMAL(10,2) NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING',
    cancellation_reason VARCHAR(500),
    rejection_reason VARCHAR(500),
    created_at DATETIME NOT NULL,
    accepted_at DATETIME,
    started_at DATETIME,
    completed_at DATETIME,
    cancelled_at DATETIME,
    INDEX idx_booking_citizen (citizen_id),
    INDEX idx_booking_assistant (assistant_id),
    INDEX idx_booking_date (booking_date),
    INDEX idx_booking_status (status),
    CONSTRAINT fk_booking_citizen FOREIGN KEY (citizen_id) REFERENCES users(id),
    CONSTRAINT fk_booking_assistant FOREIGN KEY (assistant_id) REFERENCES users(id),
    CONSTRAINT fk_booking_category FOREIGN KEY (service_category_id) REFERENCES service_categories(id)
);

CREATE TABLE IF NOT EXISTS payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL UNIQUE,
    amount DECIMAL(10,2) NOT NULL,
    payment_method VARCHAR(60) NOT NULL,
    transaction_reference VARCHAR(80) NOT NULL UNIQUE,
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING',
    payment_timestamp DATETIME NOT NULL,
    notes VARCHAR(500),
    CONSTRAINT fk_payment_booking FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS reviews (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL UNIQUE,
    citizen_id BIGINT NOT NULL,
    assistant_id BIGINT NOT NULL,
    rating INT NOT NULL,
    feedback VARCHAR(1500) NOT NULL,
    complaint BOOLEAN NOT NULL DEFAULT FALSE,
    complaint_status VARCHAR(30) NOT NULL DEFAULT 'NONE',
    admin_response VARCHAR(1000),
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_review_booking FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE CASCADE,
    CONSTRAINT fk_review_citizen FOREIGN KEY (citizen_id) REFERENCES users(id),
    CONSTRAINT fk_review_assistant FOREIGN KEY (assistant_id) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    type VARCHAR(35) NOT NULL,
    related_booking_id BIGINT,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL,
    INDEX idx_notification_recipient (recipient_id),
    CONSTRAINT fk_notification_user FOREIGN KEY (recipient_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS activity_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_email VARCHAR(150),
    actor_role VARCHAR(40),
    action VARCHAR(120) NOT NULL,
    entity_type VARCHAR(60),
    entity_id BIGINT,
    details VARCHAR(1500),
    created_at DATETIME NOT NULL,
    INDEX idx_activity_created (created_at)
);
