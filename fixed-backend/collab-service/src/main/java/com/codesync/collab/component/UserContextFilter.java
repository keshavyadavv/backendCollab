package com.codesync.collab.component;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@Slf4j
public class UserContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String username = request.getHeader("X-Username");
        String role = request.getHeader("X-Role");
        String authHeader = request.getHeader("Authorization");

        if (username != null && !username.trim().isEmpty() && role != null && !role.trim().isEmpty()) {

            String roleWithPrefix = role.toUpperCase().startsWith("ROLE_")
                    ? role.toUpperCase()
                    : "ROLE_" + role.toUpperCase();

            List<SimpleGrantedAuthority> authorities = List.of(
                    new SimpleGrantedAuthority(roleWithPrefix)
            );

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(username, authHeader, authorities);

            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.debug("Authenticated request for user {} with role {}", username, roleWithPrefix);
        } else {
            SecurityContextHolder.clearContext();
            log.debug("Missing X-Username or X-Role headers");
        }

        filterChain.doFilter(request, response);
    }
}
