package com.codesync.notification.component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.util.List;

@Component
@Slf4j
public class UserContextFilter extends OncePerRequestFilter {

    @Value("${jwt.secret:}")
    private String jwtSecret;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String username = request.getHeader("X-Username");
        String role = request.getHeader("X-Role");
        String userIdHeader = request.getHeader("X-User-Id");
        String authHeader = request.getHeader("Authorization");

        if ((username == null || username.isBlank() || role == null || role.isBlank())
                && authHeader != null && authHeader.startsWith("Bearer ")) {
            Claims claims = parseClaims(authHeader.substring(7).trim());
            if (claims != null) {
                username = claims.getSubject();
                role = claims.get("role", String.class);
                Object principalId = claims.get("userId");
                if (principalId == null) {
                    principalId = claims.get("adminId");
                }
                userIdHeader = principalId == null ? userIdHeader : String.valueOf(principalId);
            }
        }

        if (username != null && !username.isBlank() && role != null && !role.isBlank()) {
            String roleWithPrefix = role.toUpperCase().startsWith("ROLE_") ? role.toUpperCase() : "ROLE_" + role.toUpperCase();
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    username,
                    authHeader,
                    List.of(new SimpleGrantedAuthority(roleWithPrefix))
            );
            if (userIdHeader != null && !userIdHeader.isBlank()) {
                try {
                    authentication.setDetails(Integer.valueOf(userIdHeader));
                } catch (NumberFormatException ignored) {
                    authentication.setDetails(userIdHeader);
                }
            }
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    private Claims parseClaims(String token) {
        if (jwtSecret == null || jwtSecret.isBlank() || token == null || token.isBlank()) {
            return null;
        }
        try {
            SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes());
            return Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (Exception ex) {
            log.debug("Unable to parse JWT in notification filter: {}", ex.getMessage());
            return null;
        }
    }
}
