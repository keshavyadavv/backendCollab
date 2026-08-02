package com.codesync.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthServiceApplicationTests {

    @Test
    void applicationCanBeInstantiated() {
        assertThat(new AuthServiceApplication()).isNotNull();
    }
}
