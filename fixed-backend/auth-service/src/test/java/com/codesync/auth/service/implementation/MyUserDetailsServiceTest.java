package com.codesync.auth.service.implementation;

import com.codesync.auth.entity.User;
import com.codesync.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MyUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    private MyUserDetailsService myUserDetailsService;

    @BeforeEach
    void setUp() {
        myUserDetailsService = new MyUserDetailsService();
        ReflectionTestUtils.setField(myUserDetailsService, "repo", userRepository);
    }

    @Test
    void loadUserByUsernameReturnsPrincipalWhenUserExists() {
        User user = new User();
        user.setUserName("keshav");
        user.setPasswordHash("encoded");
        user.setRole("USER");
        when(userRepository.findByUserName("keshav")).thenReturn(Optional.of(user));

        UserDetails details = myUserDetailsService.loadUserByUsername("keshav");

        assertThat(details.getUsername()).isEqualTo("keshav");
        assertThat(details.getPassword()).isEqualTo("encoded");
    }

    @Test
    void loadUserByUsernameThrowsWhenMissing() {
        when(userRepository.findByUserName("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> myUserDetailsService.loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessageContaining("username not found");
    }
}
