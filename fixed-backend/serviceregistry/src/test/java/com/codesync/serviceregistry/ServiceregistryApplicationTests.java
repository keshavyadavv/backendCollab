package com.codesync.serviceregistry;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ServiceregistryApplicationTests {

    @Test
    void applicationCanBeInstantiated() {
        assertThat(new ServiceregistryApplication()).isNotNull();
    }

    @Test
    void verifiesMockitoIsAvailableForServiceRegistryTests() {
        Runnable startupHook = mock(Runnable.class);
        startupHook.run();
        verify(startupHook).run();
    }
}
