package com.codesync.auth.filter;

import com.codesync.auth.service.implementation.JwtService;
import com.codesync.auth.service.implementation.MyUserDetailsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtFilterTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private MyUserDetailsService userDetailsService;

    private JwtFilter jwtFilter;

    @BeforeEach
    void setUp() {
        jwtFilter = new JwtFilter(jwtService, userDetailsService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void doFilterSkipsPublicEndpoint() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/auth/login");

        jwtFilter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        verifyNoInteractions(jwtService, userDetailsService);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void doFilterAuthenticatesAdminFromTokenRole() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/admin/applications");
        request.addHeader("Authorization", "Bearer admin-token");

        when(jwtService.extractUserName("admin-token")).thenReturn("admin");
        when(jwtService.extractRole("admin-token")).thenReturn("ADMIN");
        when(jwtService.isTokenValid("admin-token", "admin")).thenReturn(true);

        jwtFilter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo("admin");
        assertThat(authentication.getAuthorities()).extracting("authority").contains("ROLE_ADMIN");
        verify(userDetailsService, never()).loadUserByUsername(anyString());
    }

    @Test
    void doFilterAuthenticatesRegularUserFromToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/projects");
        request.addHeader("Authorization", "Bearer user-token");

        UserDetails userDetails = User.withUsername("keshav")
                .password("x")
                .authorities("ROLE_USER")
                .build();

        when(jwtService.extractUserName("user-token")).thenReturn("keshav");
        when(jwtService.extractRole("user-token")).thenReturn("USER");
        when(userDetailsService.loadUserByUsername("keshav")).thenReturn(userDetails);
        when(jwtService.validateToken("user-token", userDetails)).thenReturn(true);

        jwtFilter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isEqualTo(userDetails);
        assertThat(authentication.getAuthorities()).extracting("authority").contains("ROLE_USER");
    }
}
