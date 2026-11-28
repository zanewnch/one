package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code stock.positions} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class PositionRepository {

    private final DSLContext dsl;
}
