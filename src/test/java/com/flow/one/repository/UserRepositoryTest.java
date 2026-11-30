package com.flow.one.repository;

import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Autowired;

import com.flow.one.support.RepositoryTest;

@RepositoryTest
public class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DSLContext dsl;
}
