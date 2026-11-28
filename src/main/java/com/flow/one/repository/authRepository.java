package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import jakarta.annotation.Resource;
import jakarta.annotation.Resource;

@Service
@RequiredArgsConstructor
@Repository
public class authRepository {
  private final DSLContext dsl;

  public insertUser(){
    var sql = """
        insert into
        """;

    dsl.resultQuery(sql)
  }

}
