package com.flow.one.security;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 從資料庫載入使用者帳號與 RBAC 權限，供 Spring Security 驗證使用。
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class CustomUserDetailsService {

}
