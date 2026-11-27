package edu.css.purchases.handler;

public record LoginResponse(String accessToken, String tokenType, long expiresIn) {}
