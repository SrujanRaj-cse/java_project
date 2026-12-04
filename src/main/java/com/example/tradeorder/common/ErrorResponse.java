package com.example.tradeorder.common;
import java.time.Instant;
public record ErrorResponse(Instant timestamp, int status, String error, String message, String path, String correlationId) {}
