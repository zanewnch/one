package com.flow.one.dto.auth;

import java.time.OffsetDateTime;

public record UserResponse(String username, boolean enabled, OffsetDateTime createdAt) {
}
