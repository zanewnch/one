package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * {@code auth.roles} 與 {@code auth.role_permissions} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class RoleRepository {

    private final DSLContext dsl;
}
