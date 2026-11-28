package com.example.medicine.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService tokenService;
    private final String internalServiceToken;

    public JwtAuthenticationFilter(
            JwtTokenService tokenService,
            @Value("${internal.service-token:}") String internalServiceToken
    ) {
        this.tokenService = tokenService;
        this.internalServiceToken = internalServiceToken;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws ServletException, IOException {
        String internalToken = request.getHeader("X-Internal-Service-Token");
        if (internalServiceToken != null
                && !internalServiceToken.isBlank()
                && internalServiceToken.equals(internalToken)) {
            var internalAuth = new UsernamePasswordAuthenticationToken(
                    "order-service",
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_INTERNAL"))
            );
            SecurityContextHolder.getContext().setAuthentication(internalAuth);
            chain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = tokenService.claims(header.substring(7));
                String role = claims.get("role", String.class);
                Number userId = claims.get("userId", Number.class);
                if (role == null || role.isBlank() || userId == null) {
                    SecurityContextHolder.clearContext();
                } else {
                    String normalizedRole = role.trim().toUpperCase();
                    JwtPrincipal principal = new JwtPrincipal(userId.longValue(), claims.getSubject(), normalizedRole);
                    var authentication = new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + normalizedRole))
                    );
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (RuntimeException ex) {
                SecurityContextHolder.clearContext();
            }
        }

        chain.doFilter(request, response);
    }
}
