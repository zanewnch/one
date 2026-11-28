package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code rag.chunks} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class ChunkRepository {

    private final DSLContext dsl;
}
