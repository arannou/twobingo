package com.twobingo.service;

import com.corundumstudio.socketio.SocketIOServer;
import com.twobingo.app.TwobingoApplication;
import com.twobingo.model.User;
import com.twobingo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

/**
 * TBBUG-011: creating the account and linking the guest games are one transaction.
 * Runs on the in-memory H2 database, with the real transaction manager.
 */
@SpringBootTest(classes = TwobingoApplication.class)
@ActiveProfiles("test")
class RegistrationTransactionTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @MockitoSpyBean
    private ParticipationService participationService;

    // RETURNS_MOCKS: the socket handler registers its listeners on a mocked namespace at startup
    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    @Test
    void registerUser_whenLinkingFails_doesNotCreateTheAccount() {
        String username = "user-" + UUID.randomUUID().toString().substring(0, 8);
        doThrow(new IllegalStateException("database error"))
                .when(participationService).linkGuestParticipations(any(User.class), anyString(), anyString());

        User user = new User();
        user.setUsername(username);
        user.setPassword("grid-secret-1");
        assertThatThrownBy(() -> userService.registerUser(user, "guest-token", "Toto", "203.0.113.1"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.findByUsername(username)).isEmpty();
    }
}
