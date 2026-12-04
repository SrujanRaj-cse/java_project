CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE TABLE accounts (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id),
    cash_balance NUMERIC(19, 4) NOT NULL DEFAULT 0,
    reserved_cash NUMERIC(19, 4) NOT NULL DEFAULT 0,
    currency VARCHAR(3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- Cash cannot be negative after deposits or settlements.
    CONSTRAINT ck_accounts_cash_balance_nonnegative CHECK (cash_balance >= 0),
    -- Reserved cash cannot be negative after order reservation changes.
    CONSTRAINT ck_accounts_reserved_cash_nonnegative CHECK (reserved_cash >= 0),
    -- Available cash (balance minus reserved) cannot become negative.
    CONSTRAINT ck_accounts_reserved_cash_within_balance CHECK (reserved_cash <= cash_balance)
);

CREATE TABLE stocks (
    id BIGSERIAL PRIMARY KEY,
    symbol VARCHAR(16) NOT NULL,
    name VARCHAR(200) NOT NULL,
    exchange VARCHAR(32) NOT NULL,
    last_traded_price NUMERIC(19, 4) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_stocks_symbol UNIQUE (symbol)
);

CREATE TABLE orders (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES accounts (id),
    stock_id BIGINT NOT NULL REFERENCES stocks (id),
    side VARCHAR(8) NOT NULL,
    -- Phase 2 request validation must reject scale > 4 before insert; NUMERIC alone can coerce excess scale.
    price NUMERIC(19, 4) NOT NULL,
    quantity BIGINT NOT NULL,
    filled_quantity BIGINT NOT NULL DEFAULT 0,
    status VARCHAR(24) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_orders_account_idempotency_key UNIQUE (account_id, idempotency_key),
    -- An order must request at least one share.
    CONSTRAINT ck_orders_quantity_positive CHECK (quantity > 0),
    -- A limit order must have a positive price.
    CONSTRAINT ck_orders_price_positive CHECK (price > 0),
    -- Filled shares must stay between zero and the requested quantity.
    CONSTRAINT ck_orders_filled_quantity_range CHECK (filled_quantity >= 0 AND filled_quantity <= quantity)
);

CREATE TABLE trades (
    id BIGSERIAL PRIMARY KEY,
    stock_id BIGINT NOT NULL REFERENCES stocks (id),
    buy_order_id BIGINT NOT NULL REFERENCES orders (id),
    sell_order_id BIGINT NOT NULL REFERENCES orders (id),
    price NUMERIC(19, 4) NOT NULL,
    quantity BIGINT NOT NULL,
    executed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- A trade must transfer at least one share.
    CONSTRAINT ck_trades_quantity_positive CHECK (quantity > 0),
    -- A trade cannot execute at a zero or negative price.
    CONSTRAINT ck_trades_price_positive CHECK (price > 0)
);

CREATE TABLE holdings (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES accounts (id),
    stock_id BIGINT NOT NULL REFERENCES stocks (id),
    quantity BIGINT NOT NULL DEFAULT 0,
    reserved_quantity BIGINT NOT NULL DEFAULT 0,
    average_cost NUMERIC(19, 4) NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_holdings_account_stock UNIQUE (account_id, stock_id),
    -- A position cannot contain a negative number of shares.
    CONSTRAINT ck_holdings_quantity_nonnegative CHECK (quantity >= 0),
    -- Reserved shares cannot be negative.
    CONSTRAINT ck_holdings_reserved_quantity_nonnegative CHECK (reserved_quantity >= 0),
    -- Available shares (quantity minus reserved) cannot become negative.
    CONSTRAINT ck_holdings_reserved_quantity_within_quantity CHECK (reserved_quantity <= quantity)
);

CREATE TABLE audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_user_id BIGINT,
    entity_type VARCHAR(64) NOT NULL,
    entity_id VARCHAR(100) NOT NULL,
    action VARCHAR(64) NOT NULL,
    before_state JSONB,
    after_state JSONB,
    correlation_id VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Supports open-book recovery/lookup by stock, side, status, price priority, then time.
CREATE INDEX ix_orders_stock_side_status_price_created
    ON orders (stock_id, side, status, price, created_at);
-- Supports an account's order history ordered newest first (the query may scan this index backward).
CREATE INDEX ix_orders_account_created ON orders (account_id, created_at);
-- Supports chronological trade history for a stock.
CREATE INDEX ix_trades_stock_executed ON trades (stock_id, executed_at);
-- Supports finding trades that reference a buy order.
CREATE INDEX ix_trades_buy_order ON trades (buy_order_id);
-- Supports finding trades that reference a sell order.
CREATE INDEX ix_trades_sell_order ON trades (sell_order_id);
-- Supports audit lookup for one entity's history.
CREATE INDEX ix_audit_entity ON audit_logs (entity_type, entity_id);
-- Supports tracing all audit events for one request/correlation id.
CREATE INDEX ix_audit_correlation ON audit_logs (correlation_id);
