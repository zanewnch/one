package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code rag.documents} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class DocumentRepository {

    private final DSLContext dsl;
}
