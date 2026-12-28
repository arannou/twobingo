package com.twobingo.service;

import com.corundumstudio.socketio.SocketIOServer;
import com.twobingo.app.TwobingoApplication;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.User;
import com.twobingo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

/**
 * TBBUG-026: the database refuses a second account with the same username.
 * Runs on the in-memory H2 database, with the schema created by Liquibase.
 */
@SpringBootTest(classes = TwobingoApplication.class)
@ActiveProfiles("test")
class UsernameUniqueConstraintTest {

    private static final String PASSWORD = "grid-secret-1";

    @Autowired
    private UserService userService;

    @MockitoSpyBean
    private UserRepository userRepository;

    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;

    // RETURNS_MOCKS: the socket handler registers its listeners on a mocked namespace at startup
    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    private static User newUser(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(PASSWORD);
        return user;
    }

    private static String uniqueName() {
        return "Race-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private long countAccounts(String username) {
        return userRepository.findAll().stream().filter(user -> username.equals(user.getUsername())).count();
    }

    private void register(String username) throws Exception {
        userService.registerUser(newUser(username), null, null, UUID.randomUUID().toString());
    }

    @Test
    void registerUser_sameUsernameAtTheSameMoment_secondUserIsRefused() throws Exception {
        String username = uniqueName();
        // both users pass the check before any of them is saved
        doReturn(Optional.empty()).when(userRepository).findByUsername(username);

        register(username);
        assertThatThrownBy(() -> register(username))
                .isInstanceOfSatisfying(ValidationException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USERNAME_USED));

        assertThat(countAccounts(username)).isEqualTo(1);
    }

    @Test
    void registerUser_sameUsernameWithAnotherCase_isAccepted() throws Exception {
        String username = uniqueName();

        register(username);
        register(username.toUpperCase());

        assertThat(countAccounts(username)).isEqualTo(1);
        assertThat(countAccounts(username.toUpperCase())).isEqualTo(1);
    }

    @Test
    void createUser_otherIntegrityError_isNotHidden() {
        String username = uniqueName();
        // too long for the password column
        doReturn("x".repeat(300)).when(passwordEncoder).encode(any());

        assertThatThrownBy(() -> userService.createUser(newUser(username)))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(countAccounts(username)).isZero();
    }
}
