package com.example.demo.security;

public record JwtPrincipal(Long userId, String email, String role) {
}
