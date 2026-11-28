package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code stock.stocks} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class StockRepository {

    private final DSLContext dsl;
}
