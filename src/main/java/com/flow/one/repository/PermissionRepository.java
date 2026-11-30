package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code auth.permissions} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class PermissionRepository {

    private final DSLContext dsl;
}
