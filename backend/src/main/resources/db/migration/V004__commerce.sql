-- V004: Quotes, idempotency, payment attempts, order versioning
CREATE TABLE IF NOT EXISTS quotes (
    quote_id VARCHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    kitchen_public_id VARCHAR(64) NOT NULL,
    address_id BIGINT,
    delivery_address VARCHAR(500) NOT NULL,
    subtotal_paise BIGINT NOT NULL CHECK (subtotal_paise >= 0),
    delivery_fee_paise BIGINT NOT NULL CHECK (delivery_fee_paise >= 0),
    charges_paise BIGINT NOT NULL CHECK (charges_paise >= 0),
    discount_paise BIGINT NOT NULL DEFAULT 0 CHECK (discount_paise >= 0),
    total_paise BIGINT NOT NULL CHECK (total_paise >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    items_json VARCHAR(4000) NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE orders ADD COLUMN IF NOT EXISTS public_id VARCHAR(64) UNIQUE;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS kitchen_public_id VARCHAR(64);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS total_paise BIGINT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS subtotal_paise BIGINT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_fee_paise BIGINT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS charges_paise BIGINT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS currency VARCHAR(3) NOT NULL DEFAULT 'INR';
ALTER TABLE orders ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS assigned_rider_id BIGINT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS quote_id VARCHAR(64);

CREATE TABLE IF NOT EXISTS idempotency_records (
    id BIGSERIAL PRIMARY KEY,
    actor_user_id BIGINT NOT NULL,
    operation VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(128) NOT NULL,
    response_status INT NOT NULL,
    response_body VARCHAR(4000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(actor_user_id, operation, idempotency_key)
);

CREATE TABLE IF NOT EXISTS payment_attempts (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id),
    provider VARCHAR(40) NOT NULL,
    merchant_ref VARCHAR(120) NOT NULL UNIQUE,
    amount_paise BIGINT NOT NULL CHECK (amount_paise >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(40) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
