package com.flow.one.repository;

import java.util.List;
import java.util.Optional;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import com.flow.one.dto.auth.UserResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * {@code auth.users} 與 {@code auth.user_roles} 資料存取類別。
 */
@Slf4j
@RequiredArgsConstructor
@Repository
public class UserRepository {

  private final DSLContext dsl;

  public List<UserResponse> getUsersAll() {
    var sql = """
        select (username, enabled, create_at)
        from auth.users
        """;

    return dsl.resultQuery(sql).fetchInto(UserResponse.class);
  }

  public Optional<Long> insertUser(String username, String passwordHash) {
    var sql = """
        INSERT INTO auth.users(username,password_hash)
        VALUES (?,?)
        RETURNING user_id
        """;

    return dsl.resultQuery(sql, username, passwordHash).fetchOptionalInto(long.class);
  }

  public Optional<Long> disableUser(String username) {
    var sql = """
        UPDATE auth.users
        SET enabled = false
        WHERE username = ?
        RETURNING user_id
        """;

    return dsl.resultQuery(sql, username).fetchOptionalInto(Long.class);
  }

}
