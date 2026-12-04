package com.example.tradeorder.user;

import java.time.Instant;

public final class UserMapper {
    private UserMapper() {}

    public static User toEntity(CreateUserRequest request) {
        return new User(request.email(), request.fullName(), Instant.now());
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getCreatedAt());
    }
}
