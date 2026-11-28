package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code stock.trade_orders} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class TradeOrderRepository {

    private final DSLContext dsl;
}
