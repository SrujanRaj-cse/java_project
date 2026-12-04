package com.example.tradeorder.auth;

public record AuthResponse(String accessToken, String tokenType, long expiresInSeconds,
                           long userId, String role) {}
