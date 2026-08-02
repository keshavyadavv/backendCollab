package com.codesync.apigateway;

import com.codesync.apigateway.util.JwtService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ApiGatewayJwtParameterizedTests {

    private static final String SECRET = "01234567890123456789012345678901";

    @ParameterizedTest(name = "token pair {index}: {0} / {1}")
    @MethodSource("userRolePairs")
    void jwtServiceRoundTripsUsernameAndRole(String username, String role) {
        JwtService jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretKey", SECRET);

        String token = jwtService.generateToken(username, role);

        assertThat(jwtService.extractUsername(token)).isEqualTo(username);
        assertThat(jwtService.extractRole(token)).isEqualTo(role);
        assertThat(jwtService.isTokenExpired(jwtService.validateTokenAndGetClaims(token))).isFalse();
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> userRolePairs() {
        return IntStream.rangeClosed(1, 48)
                .mapToObj(i -> org.junit.jupiter.params.provider.Arguments.of("gateway-user-" + i, "ROLE_" + i));
    }
}
