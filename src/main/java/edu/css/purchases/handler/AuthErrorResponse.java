package edu.css.purchases.handler;

public record AuthErrorResponse(String code, String message, String correlationId) {}
