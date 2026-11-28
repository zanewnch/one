package com.flow.one.repository;

import static com.flow.one.jooq.auth.Tables.PERMISSIONS;
import static com.flow.one.jooq.auth.Tables.ROLES;
import static com.flow.one.jooq.auth.Tables.ROLE_PERMISSIONS;
import static com.flow.one.jooq.auth.Tables.USERS;
import static com.flow.one.jooq.auth.Tables.USER_ROLES;

import java.util.Optional;
import java.util.Set;

import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import com.flow.one.jooq.auth.tables.records.UsersRecord;

import lombok.RequiredArgsConstructor;

/**
 * {@code auth.users} 與 RBAC 權限查詢資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class UserRepository {

    private final DSLContext dsl;

    /**
     * 依帳號查詢使用者資料（供登入驗證使用）。
     */
    public Optional<UsersRecord> findByUsername(String username) {
        return dsl.selectFrom(USERS)
                .where(USERS.USERNAME.eq(username))
                .fetchOptional();
    }

    /**
     * 查詢使用者的所有授權字串（包含 {@code ROLE_} 前綴角色與權限點）。
     */
    public Set<String> findAuthoritiesByUserId(Long userId) {
        var rolesQuery = dsl.select(DSL.concat(DSL.inline("ROLE_"), ROLES.CODE))
                .from(USER_ROLES)
                .join(ROLES).on(USER_ROLES.ROLE_ID.eq(ROLES.ROLE_ID))
                .where(USER_ROLES.USER_ID.eq(userId));

        var permissionsQuery = dsl.select(PERMISSIONS.CODE)
                .from(USER_ROLES)
                .join(ROLE_PERMISSIONS).on(USER_ROLES.ROLE_ID.eq(ROLE_PERMISSIONS.ROLE_ID))
                .join(PERMISSIONS).on(ROLE_PERMISSIONS.PERMISSION_ID.eq(PERMISSIONS.PERMISSION_ID))
                .where(USER_ROLES.USER_ID.eq(userId));

        return rolesQuery.union(permissionsQuery)
                .fetchSet(0, String.class);
    }

    /**
     * 新增使用者並回傳產生的 {@code user_id}。
     */
    public Long insertUser(String username, String passwordHash) {
        return dsl.insertInto(USERS)
                .set(USERS.USERNAME, username)
                .set(USERS.PASSWORD_HASH, passwordHash)
                .returningResult(USERS.USER_ID)
                .fetchOne(USERS.USER_ID);
    }
}
