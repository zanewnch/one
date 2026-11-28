-- 1. 上市股票主檔（來源：TWSE OpenAPI STOCK_DAY_ALL）
CREATE TABLE stocks (
    symbol TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    market TEXT NOT NULL DEFAULT 'TWSE'
);

-- 2. 股票日線行情（來源：TWSE STOCK_DAY_ALL + STOCK_DAY 歷史月報）
CREATE TABLE daily_prices (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    symbol TEXT NOT NULL,
    trade_date DATE NOT NULL,
    open_price NUMERIC(10, 2) NOT NULL,
    high_price NUMERIC(10, 2) NOT NULL,
    low_price NUMERIC(10, 2) NOT NULL,
    close_price NUMERIC(10, 2) NOT NULL,
    price_change NUMERIC(10, 2),
    trade_volume BIGINT NOT NULL,
    trade_value BIGINT NOT NULL,
    transaction_count INTEGER NOT NULL,
    UNIQUE (symbol, trade_date),
    CONSTRAINT fk_daily_prices_stock
        FOREIGN KEY (symbol) REFERENCES stocks(symbol)
);

-- 3. 模擬交易帳戶（練多執行緒寫入競爭：扣款餘額、樂觀鎖 / 悲觀鎖）
-- 刻意不加 CHECK (cash_balance >= 0)，方便在無鎖基線實驗觀察超扣成負數的現象
CREATE TABLE trading_accounts (
    account_id TEXT PRIMARY KEY,
    owner_name TEXT NOT NULL,
    cash_balance NUMERIC(14, 2) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

-- 4. 模擬委託單（搭配 idempotency_key 練冪等，並用來核對餘額扣減總額）
CREATE TABLE trade_orders (
    order_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id TEXT NOT NULL,
    symbol TEXT NOT NULL,
    side TEXT NOT NULL CHECK (side IN ('BUY', 'SELL')),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(10, 2) NOT NULL,
    total_amount NUMERIC(14, 2) NOT NULL,
    idempotency_key TEXT UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_trade_orders_account
        FOREIGN KEY (account_id) REFERENCES trading_accounts(account_id),
    CONSTRAINT fk_trade_orders_stock
        FOREIGN KEY (symbol) REFERENCES stocks(symbol)
);

CREATE INDEX idx_daily_prices_symbol_date ON daily_prices(symbol, trade_date DESC);
CREATE INDEX idx_daily_prices_trade_date ON daily_prices(trade_date DESC);
CREATE INDEX idx_trade_orders_account_id ON trade_orders(account_id);
CREATE INDEX idx_trade_orders_symbol ON trade_orders(symbol);

-- 5. 模擬持倉（練賣超競爭、與 trading_accounts 跨表雙資源鎖定）
-- 刻意不加 CHECK (quantity >= 0)，方便在無鎖基線實驗觀察賣超成負數的現象
CREATE TABLE positions (
    position_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id TEXT NOT NULL,
    symbol TEXT NOT NULL,
    quantity INTEGER NOT NULL,
    avg_cost NUMERIC(10, 2) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (account_id, symbol),
    CONSTRAINT fk_positions_account
        FOREIGN KEY (account_id) REFERENCES trading_accounts(account_id),
    CONSTRAINT fk_positions_stock
        FOREIGN KEY (symbol) REFERENCES stocks(symbol)
);

CREATE INDEX idx_positions_account_id ON positions(account_id);
