package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code stock.trading_accounts} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class TradingAccountRepository {

    private final DSLContext dsl;
}
