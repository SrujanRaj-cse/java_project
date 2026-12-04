package com.example.tradeorder.user;

import java.time.Instant;

public record UserResponse(Long id, String email, String fullName, Instant createdAt) {
}
