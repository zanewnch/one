from __future__ import annotations

import argparse
import datetime as dt
import json
import ssl
import subprocess
import time
import urllib.error
import urllib.request
from decimal import Decimal, InvalidOperation
from pathlib import Path

TWSE_ALL_URL = "https://openapi.twse.com.tw/v1/exchangeReport/STOCK_DAY_ALL"
TWSE_MONTH_URL = "https://www.twse.com.tw/rwd/zh/afterTrading/STOCK_DAY?response=json&date={date}&stockNo={symbol}"

DEFAULT_HISTORY_SYMBOLS = [
    "2330",  # 台積電
    "2317",  # 鴻海
    "2454",  # 聯發科
    "2308",  # 台達電
    "2881",  # 富邦金
    "2882",  # 國泰金
    "2303",  # 聯電
    "2412",  # 中華電
    "0050",  # 元大台灣50
    "0056",  # 元大高股息
]

DEFAULT_ACCOUNTS = [
    ("acc-001", "Alice", Decimal("1000000.00")),
    ("acc-002", "Bob", Decimal("500000.00")),
    ("acc-stress", "StressTest", Decimal("100000000.00")),
]

DEFAULT_POSITIONS = [
    ("acc-001", "2330", 1000, Decimal("1000.00")),
    ("acc-001", "0050", 2000, Decimal("190.00")),
    ("acc-002", "2317", 5000, Decimal("200.00")),
    ("acc-stress", "2330", 100000, Decimal("1000.00")),
]


def build_ssl_context() -> ssl.SSLContext:
    # Python 3.13+ / OpenSSL 3.4+ 預設開啟 VERIFY_X509_STRICT，
    # TWSE 憑證鏈缺少 Subject Key Identifier 會驗證失敗；僅關閉 STRICT 旗標並保留完整憑證與主機驗證。
    ctx = ssl.create_default_context()
    ctx.verify_flags &= ~ssl.VERIFY_X509_STRICT
    return ctx


def fetch_json(url: str, ctx: ssl.SSLContext, retries: int = 3) -> object:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": "Mozilla/5.0",
            "Accept": "application/json",
        },
    )
    last_err: Exception | None = None
    for attempt in range(retries):
        try:
            with urllib.request.urlopen(req, context=ctx, timeout=25) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, TimeoutError) as exc:
            last_err = exc
            if attempt + 1 < retries:
                time.sleep(1.0 * (attempt + 1))
    assert last_err is not None
    raise last_err


def parse_roc_compact_date(raw: str) -> str | None:
    text = raw.strip()
    if len(text) < 6 or not text.isdigit():
        return None
    year = int(text[:-4]) + 1911
    month = int(text[-4:-2])
    day = int(text[-2:])
    return f"{year:04d}-{month:02d}-{day:02d}"


def parse_roc_slash_date(raw: str) -> str | None:
    parts = raw.strip().split("/")
    if len(parts) != 3:
        return None
    year = int(parts[0]) + 1911
    month = int(parts[1])
    day = int(parts[2])
    return f"{year:04d}-{month:02d}-{day:02d}"


def parse_decimal(raw: str) -> Decimal | None:
    text = raw.strip().replace(",", "")
    if not text or text in {"--", "---", "N/A"} or text.startswith("X"):
        return None
    try:
        return Decimal(text)
    except InvalidOperation:
        return None


def parse_int(raw: str) -> int | None:
    text = raw.strip().replace(",", "")
    if not text or text in {"--", "---", "N/A"}:
        return None
    try:
        return int(text)
    except ValueError:
        return None


def sql_str(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def sql_num(value: Decimal | int | None) -> str:
    return "NULL" if value is None else str(value)


def recent_month_starts(reference_date: dt.date, months: int) -> list[str]:
    result: list[str] = []
    year, month = reference_date.year, reference_date.month
    for _ in range(months):
        result.append(f"{year:04d}{month:02d}01")
        month -= 1
        if month == 0:
            month = 12
            year -= 1
    result.reverse()
    return result


def collect_data(
    symbols: list[str],
    months: int,
    delay: float,
    cache_dir: Path,
) -> tuple[dict[str, str], dict[tuple[str, str], tuple[Decimal, Decimal, Decimal, Decimal, Decimal | None, int, int, int]]]:
    ctx = build_ssl_context()
    cache_dir.mkdir(parents=True, exist_ok=True)

    print(f"[twse] Fetching {TWSE_ALL_URL} ...")
    all_rows = fetch_json(TWSE_ALL_URL, ctx)
    assert isinstance(all_rows, list)
    (cache_dir / "stock_day_all.json").write_text(
        json.dumps(all_rows, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )

    stocks: dict[str, str] = {}
    prices: dict[
        tuple[str, str],
        tuple[Decimal, Decimal, Decimal, Decimal, Decimal | None, int, int, int],
    ] = {}
    latest_date: dt.date | None = None

    for row in all_rows:
        symbol = str(row.get("Code", "")).strip()
        name = str(row.get("Name", "")).strip()
        if not symbol or not name:
            continue
        stocks[symbol] = name

        trade_date = parse_roc_compact_date(str(row.get("Date", "")))
        if trade_date:
            parsed_d = dt.date.fromisoformat(trade_date)
            if latest_date is None or parsed_d > latest_date:
                latest_date = parsed_d

        open_p = parse_decimal(str(row.get("OpeningPrice", "")))
        high_p = parse_decimal(str(row.get("HighestPrice", "")))
        low_p = parse_decimal(str(row.get("LowestPrice", "")))
        close_p = parse_decimal(str(row.get("ClosingPrice", "")))
        change_p = parse_decimal(str(row.get("Change", "")))
        vol = parse_int(str(row.get("TradeVolume", "")))
        val = parse_int(str(row.get("TradeValue", "")))
        tx = parse_int(str(row.get("Transaction", "")))

        if (
            trade_date
            and open_p is not None
            and high_p is not None
            and low_p is not None
            and close_p is not None
            and vol is not None
            and val is not None
            and tx is not None
        ):
            prices[(symbol, trade_date)] = (open_p, high_p, low_p, close_p, change_p, vol, val, tx)

    ref_date = latest_date or dt.date.today()
    month_dates = recent_month_starts(ref_date, months)
    history_dump: dict[str, list[object]] = {}

    for symbol in symbols:
        if symbol not in stocks:
            stocks[symbol] = symbol
        history_dump[symbol] = []
        for yyyymmdd in month_dates:
            url = TWSE_MONTH_URL.format(date=yyyymmdd, symbol=symbol)
            payload = fetch_json(url, ctx)
            assert isinstance(payload, dict)
            if payload.get("stat") == "OK":
                rows = payload.get("data") or []
                history_dump[symbol].append({"month": yyyymmdd, "rows": rows})
                for item in rows:
                    if not isinstance(item, list) or len(item) < 9:
                        continue
                    trade_date = parse_roc_slash_date(str(item[0]))
                    vol = parse_int(str(item[1]))
                    val = parse_int(str(item[2]))
                    open_p = parse_decimal(str(item[3]))
                    high_p = parse_decimal(str(item[4]))
                    low_p = parse_decimal(str(item[5]))
                    close_p = parse_decimal(str(item[6]))
                    change_p = parse_decimal(str(item[7]))
                    tx = parse_int(str(item[8]))
                    if (
                        trade_date
                        and open_p is not None
                        and high_p is not None
                        and low_p is not None
                        and close_p is not None
                        and vol is not None
                        and val is not None
                        and tx is not None
                    ):
                        prices[(symbol, trade_date)] = (
                            open_p,
                            high_p,
                            low_p,
                            close_p,
                            change_p,
                            vol,
                            val,
                            tx,
                        )
            time.sleep(delay)
        print(f"[twse] Fetched {months} months for {symbol} ({stocks[symbol]})")

    (cache_dir / "stock_day_history.json").write_text(
        json.dumps(history_dump, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    return stocks, prices


def build_sql(
    stocks: dict[str, str],
    prices: dict[
        tuple[str, str],
        tuple[Decimal, Decimal, Decimal, Decimal, Decimal | None, int, int, int],
    ],
    reset_accounts: bool,
) -> str:
    lines: list[str] = ["BEGIN;"]

    stock_values = ",\n    ".join(
        f"({sql_str(symbol)}, {sql_str(name)}, 'TWSE')"
        for symbol, name in sorted(stocks.items())
    )
    lines.append(
        "INSERT INTO stock.stocks (symbol, name, market) VALUES\n    "
        + stock_values
        + "\nON CONFLICT (symbol) DO UPDATE SET name = EXCLUDED.name, market = EXCLUDED.market;"
    )

    if prices:
        price_values = ",\n    ".join(
            f"({sql_str(symbol)}, DATE {sql_str(trade_date)}, "
            f"{sql_num(open_p)}, {sql_num(high_p)}, {sql_num(low_p)}, {sql_num(close_p)}, "
            f"{sql_num(change_p)}, {vol}, {val}, {tx})"
            for (symbol, trade_date), (open_p, high_p, low_p, close_p, change_p, vol, val, tx)
            in sorted(prices.items())
        )
        lines.append(
            "INSERT INTO stock.daily_prices "
            "(symbol, trade_date, open_price, high_price, low_price, close_price, "
            "price_change, trade_volume, trade_value, transaction_count) VALUES\n    "
            + price_values
            + "\nON CONFLICT (symbol, trade_date) DO UPDATE SET "
            "open_price = EXCLUDED.open_price, "
            "high_price = EXCLUDED.high_price, "
            "low_price = EXCLUDED.low_price, "
            "close_price = EXCLUDED.close_price, "
            "price_change = EXCLUDED.price_change, "
            "trade_volume = EXCLUDED.trade_volume, "
            "trade_value = EXCLUDED.trade_value, "
            "transaction_count = EXCLUDED.transaction_count;"
        )

    if reset_accounts:
        lines.append("TRUNCATE TABLE stock.trade_orders, stock.positions RESTART IDENTITY;")

    account_values = ",\n    ".join(
        f"({sql_str(acc_id)}, {sql_str(owner)}, {balance}, 0)"
        for acc_id, owner, balance in DEFAULT_ACCOUNTS
    )
    conflict_action = (
        "DO UPDATE SET owner_name = EXCLUDED.owner_name, cash_balance = EXCLUDED.cash_balance, version = 0"
        if reset_accounts
        else "DO NOTHING"
    )
    lines.append(
        "INSERT INTO stock.trading_accounts (account_id, owner_name, cash_balance, version) VALUES\n    "
        + account_values
        + f"\nON CONFLICT (account_id) {conflict_action};"
    )

    latest_close_by_symbol: dict[str, Decimal] = {}
    for (symbol, _trade_date), (_o, _h, _l, close_p, _chg, _vol, _val, _tx) in sorted(prices.items()):
        latest_close_by_symbol[symbol] = close_p

    position_values = ",\n    ".join(
        f"({sql_str(acc_id)}, {sql_str(symbol)}, {qty}, "
        f"{latest_close_by_symbol.get(symbol, fallback_cost)}, 0)"
        for acc_id, symbol, qty, fallback_cost in DEFAULT_POSITIONS
    )
    pos_conflict_action = (
        "DO UPDATE SET quantity = EXCLUDED.quantity, avg_cost = EXCLUDED.avg_cost, version = 0"
        if reset_accounts
        else "DO NOTHING"
    )
    lines.append(
        "INSERT INTO stock.positions (account_id, symbol, quantity, avg_cost, version) VALUES\n    "
        + position_values
        + f"\nON CONFLICT (account_id, symbol) {pos_conflict_action};"
    )

    lines.append("COMMIT;")
    return "\n".join(lines) + "\n"


def run_psql(sql: str, container: str, user: str, database: str) -> None:
    cmd = [
        "wsl",
        "-e",
        "bash",
        "-lc",
        f"docker exec -i {container} psql -U {user} -d {database} -v ON_ERROR_STOP=1",
    ]
    subprocess.run(cmd, input=sql, text=True, encoding="utf-8", check=True)


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Fetch real TWSE stock data and import into the PostgreSQL container."
    )
    parser.add_argument(
        "--symbols",
        nargs="+",
        default=DEFAULT_HISTORY_SYMBOLS,
        help="Stock symbols to fetch monthly history for.",
    )
    parser.add_argument(
        "--months",
        type=int,
        default=3,
        help="How many recent months of daily history to fetch per symbol.",
    )
    parser.add_argument(
        "--delay",
        type=float,
        default=0.4,
        help="Seconds to pause between TWSE monthly requests.",
    )
    parser.add_argument(
        "--cache-dir",
        type=Path,
        default=Path("data/source/twse"),
        help="Directory to save raw TWSE JSON snapshots.",
    )
    parser.add_argument("--container", default="one-postgres")
    parser.add_argument("--user", default="one")
    parser.add_argument("--database", default="one")
    parser.add_argument(
        "--reset-accounts",
        action="store_true",
        help="Truncate trade_orders and reset trading_accounts balances to initial values.",
    )
    args = parser.parse_args()

    stocks, prices = collect_data(args.symbols, args.months, args.delay, args.cache_dir)
    sql = build_sql(stocks, prices, args.reset_accounts)
    run_psql(sql, args.container, args.user, args.database)
    print(
        f"[twse] Imported {len(stocks)} stocks, {len(prices)} daily_prices rows, "
        f"{len(DEFAULT_ACCOUNTS)} trading_accounts, and {len(DEFAULT_POSITIONS)} positions "
        f"into {args.container}/{args.database}."
    )


if __name__ == "__main__":
    main()
