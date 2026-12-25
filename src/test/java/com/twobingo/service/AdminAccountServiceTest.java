package com.twobingo.service;

import com.twobingo.model.User;
import com.twobingo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** TB-16: the admin account comes from the environment variables. */
@ExtendWith(MockitoExtension.class)
class AdminAccountServiceTest {

    private static final String PASSWORD = "grid-secret-1";

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private void start(String username, String password, String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        new AdminAccountService(userRepository, passwordEncoder, environment, username, password)
                .afterSingletonsInstantiated();
    }

    /** What the login page sends for this password. */
    private static String sent(String password) {
        return Base64.getEncoder().encodeToString(password.getBytes(StandardCharsets.ISO_8859_1));
    }

    private User admin(String username, String password) {
        User user = new User(username, "sky.svg", passwordEncoder.encode(sent(password)));
        user.setAdmin(true);
        user.setConnectionToken("open-session");
        return user;
    }

    private User savedUser() {
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void createsTheAdmin_withAPasswordThatTheLoginPageCanSend() {
        start("boss", PASSWORD);

        User saved = savedUser();
        assertThat(saved.isAdmin()).isTrue();
        assertThat(saved.getUsername()).isEqualTo("boss");
        assertThat(saved.getAvatarImagePath()).isNotNull();
        assertThat(passwordEncoder.matches(sent(PASSWORD), saved.getPassword())).isTrue();
    }

    @Test
    void withoutVariables_thereIsNoAdmin() {
        start("", "");
        verify(userRepository, never()).save(any());
    }

    @Test
    void withOnlyOneVariable_thereIsNoAdmin() {
        start("boss", " ");
        verify(userRepository, never()).save(any());
    }

    @Test
    void weakPassword_stopsTheApplication_withoutShowingIt() {
        for (String weak : List.of("admin", "short-1", "password123", "boss-account")) {
            assertThatThrownBy(() -> start("boss-account", weak))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("TWOBINGO_ADMIN_PASSWORD");
        }
        assertThatThrownBy(() -> start("boss", "azerty123"))
                .hasMessageNotContaining("azerty123").hasNoCause();
        verify(userRepository, never()).save(any());
    }

    @Test
    void weakPassword_isAcceptedInTheTestsOnly() {
        assertThatThrownBy(() -> start("admin", "admin", "dev")).isInstanceOf(IllegalStateException.class);
        start("admin", "admin", "test");
        assertThat(savedUser().isAdmin()).isTrue();
    }

    @Test
    void passwordThatTheLoginPageCannotSend_stopsTheApplication() {
        assertThatThrownBy(() -> start("boss", "grid-secret-\u20ac")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void usernameOfANormalUser_stopsTheApplication() {
        User normal = new User("boss", null, "hash");
        when(userRepository.findByUsername("boss")).thenReturn(Optional.of(normal));

        assertThatThrownBy(() -> start("boss", PASSWORD)).isInstanceOf(IllegalStateException.class);

        assertThat(normal.isAdmin()).isFalse();
        verify(userRepository, never()).save(any());
    }

    @Test
    void samePassword_changesNothing() {
        User admin = admin("boss", PASSWORD);
        when(userRepository.findByUsername("boss")).thenReturn(Optional.of(admin));
        when(userRepository.findByAdminTrue()).thenReturn(List.of(admin));

        start("boss", PASSWORD);

        verify(userRepository, never()).save(any());
        assertThat(admin.getConnectionTokenHash()).isNotNull();
    }

    @Test
    void newPassword_isSavedAndClosesTheSession() {
        User admin = admin("boss", "old-secret-1");
        when(userRepository.findByUsername("boss")).thenReturn(Optional.of(admin));

        start("boss", PASSWORD);

        assertThat(savedUser()).isSameAs(admin);
        assertThat(passwordEncoder.matches(sent(PASSWORD), admin.getPassword())).isTrue();
        assertThat(admin.getConnectionTokenHash()).isNull();
    }

    @Test
    void withoutVariables_anOldAdminCannotLogInAnyMore() {
        User admin = admin("boss", PASSWORD);
        when(userRepository.findByAdminTrue()).thenReturn(List.of(admin));

        start("", "");

        assertThat(savedUser()).isSameAs(admin);
        assertThat(passwordEncoder.matches(sent(PASSWORD), admin.getPassword())).isFalse();
        assertThat(admin.getConnectionTokenHash()).isNull();
        assertThat(admin.isAdmin()).isTrue();
    }
}
