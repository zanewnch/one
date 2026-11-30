package com.flow.one.security;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 攔截每次 HTTP 請求，從 Authorization Header 解析 JWT 並設定 SecurityContext。
 */
@Slf4j
@Component
public class JwtAuthenticationFilter {

}
