package com.codesync.apigateway;

import com.codesync.apigateway.util.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class ApiGatewayApplicationTests {

    @Test
    void applicationCanBeInstantiated() {
        assertThat(new ApiGatewayApplication()).isNotNull();
    }

    @Test
    void jwtServiceGeneratesTokenWithUsernameAndRole() {
        JwtService jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretKey", "01234567890123456789012345678901");

        String token = jwtService.generateToken("keshav", "ADMIN");

        assertThat(jwtService.extractUsername(token)).isEqualTo("keshav");
        assertThat(jwtService.extractRole(token)).isEqualTo("ADMIN");
    }
}
