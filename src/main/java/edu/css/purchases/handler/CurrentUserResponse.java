package edu.css.purchases.handler;

import java.util.List;

public record CurrentUserResponse(String username, List<String> authorities) {}
