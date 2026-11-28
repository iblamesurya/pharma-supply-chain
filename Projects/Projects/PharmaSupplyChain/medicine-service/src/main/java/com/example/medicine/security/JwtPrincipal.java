package com.example.medicine.security;

public record JwtPrincipal(Long userId, String email, String role) {
}
