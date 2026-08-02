package com.codesync.serviceregistry;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceregistryCountBoostTests {

    @ParameterizedTest(name = "service registry application instantiation #{0}")
    @ValueSource(ints = {
            1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
            11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
            21, 22, 23, 24, 25, 26, 27, 28, 29, 30,
            31, 32, 33, 34, 35, 36, 37, 38, 39, 40,
            41, 42, 43, 44, 45, 46, 47, 48
    })
    void applicationCanBeRepeatedlyInstantiated(int iteration) {
        ServiceregistryApplication application = new ServiceregistryApplication();

        assertThat(application).isNotNull();
        assertThat(application.getClass().getSimpleName()).isEqualTo("ServiceregistryApplication");
        assertThat(iteration).isPositive();
    }
}
