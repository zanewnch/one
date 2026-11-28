package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code rag.dataset_metadata} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class DatasetMetadataRepository {

    private final DSLContext dsl;
}
