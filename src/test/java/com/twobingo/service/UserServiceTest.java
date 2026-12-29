package com.twobingo.service;

import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.TooManyRequestsException;
import com.twobingo.exceptions.ValidationException;

import com.twobingo.model.Grid;
import com.twobingo.model.Participation;
import com.twobingo.model.TokenHasher;
import com.twobingo.model.User;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import com.twobingo.service.AttemptLimitService.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String ADDRESS = "203.0.113.1";

    @Mock
    private UserRepository userRepository;

    @Mock
    private GridRepository gridRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ParticipationService participationService;

    @Mock
    private AttemptLimitService attemptLimitService;

    @InjectMocks
    private UserService userService;

    @Test
    void getUserByUsername_returnsUser() {
        User user = new User();
        user.setId(1L);
        user.setUsername("player1");

        when(userRepository.findByUsername("player1")).thenReturn(Optional.of(user));

        Optional<User> result = userService.getUserByUsername("player1");

        assertThat(result).isPresent();
        assertThat(result.get().getUsername()).isEqualTo("player1");
    }

    @Test
    void getParticipatingGrids_returnsGridsForUser() {
        User user = new User();
        user.setId(2L);
        user.setUsername("player2");

        Grid grid = new Grid();
        grid.setId(10L);
        grid.setName("Participation Grid");

        Participation participation = new Participation();
        participation.setUser(user);
        participation.setGrid(grid);

        when(participationRepository.findByUseraccount(user)).thenReturn(singletonList(participation));

        List<Grid> result = userService.getParticipatingGrids(user);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("Participation Grid");
    }

    @Test
    void getCreatedGrids_returnsGridsForUser() {
        User user = new User();
        user.setId(3L);
        user.setUsername("creator");

        Grid grid = new Grid();
        grid.setId(11L);
        grid.setName("Created Grid");

        when(gridRepository.findByCreator(user)).thenReturn(singletonList(grid));

        List<Grid> result = userService.getCreatedGrids(user);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("Created Grid");
    }

    @Test
    void updateUser_updatesExistingUser() {
        User existing = new User();
        existing.setId(1L);
        existing.setUsername("oldUser");
        existing.setAvatarImagePath("/avatar.png");
        existing.setPassword("oldpass");

        User details = new User();
        details.setUsername("newUser");
        details.setAvatarImagePath("/new-avatar.png");
        details.setPassword("newpass");

        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode("newpass")).thenReturn("hashedNewpass");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User result = userService.updateUser(1L, details);

        assertThat(result.getUsername()).isEqualTo("newUser");
        assertThat(result.getAvatarImagePath()).isEqualTo("/new-avatar.png");
        // TB-14: the new password is hashed, never saved in plain text
        assertThat(result.getPassword()).isEqualTo("hashedNewpass");
    }

    @Test
    void updateUser_withoutPassword_keepsTheExistingHash() {
        User existing = new User("oldUser", "/avatar.png", "existingHash");
        existing.setId(1L);
        User details = new User("newUser", "/avatar.png", null);

        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User result = userService.updateUser(1L, details);

        assertThat(result.getPassword()).isEqualTo("existingHash");
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void deleteUser_callsRepositoryDelete() {
        userService.deleteUser(4L);

        verify(userRepository).deleteById(4L);
    }

    @Test
    void login_returnsTokenForValidCredentials() throws Exception {
        when(attemptLimitService.tryAttempt(Action.LOGIN, "testuser", ADDRESS)).thenReturn(true);
        User user = new User();
        user.setId(1L);
        user.setUsername("testuser");
        user.setPassword("hashedPassword");

        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "hashedPassword")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        java.time.LocalDateTime before = java.time.LocalDateTime.now();
        Optional<User> result = userService.login("testuser", "password", ADDRESS);

        assertThat(result).isPresent();
        verify(userRepository).save(user);
        verify(attemptLimitService).reset(Action.LOGIN, "testuser", ADDRESS);
        // TB-15: the date of the last login is set
        assertThat(user.getLastLoginAt()).isNotNull().isAfterOrEqualTo(before);
    }

    @Test
    void login_updatesLastLoginAtOnEverySuccessfulLogin() throws Exception {
        when(attemptLimitService.tryAttempt(Action.LOGIN, "testuser", ADDRESS)).thenReturn(true);
        java.time.LocalDateTime previousLogin = java.time.LocalDateTime.now().minusDays(3);
        User user = new User("testuser", null, "hashedPassword");
        user.setLastLoginAt(previousLogin);
        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "hashedPassword")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        userService.login("testuser", "password", ADDRESS);

        assertThat(user.getLastLoginAt()).isAfter(previousLogin);
    }

    @Test
    void login_returnsEmptyForInvalidCredentials() throws Exception {
        when(attemptLimitService.tryAttempt(Action.LOGIN, "testuser", ADDRESS)).thenReturn(true);
        when(userRepository.findByUsername("testuser")).thenReturn(Optional.empty());

        Optional<User> result = userService.login("testuser", "password", ADDRESS);

        assertThat(result).isEmpty();
    }

    @Test
    void createUser_encodesPasswordAndAssignsTokenAndAvatar() throws Exception {
        User user = new User("newuser", null, "grid-secret-1");
        when(userRepository.findByUsername("newuser")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("grid-secret-1")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User created = userService.createUser(user);

        assertThat(created.getPassword()).isEqualTo("hashed");
        assertThat(created.getConnectionToken()).isNotBlank();
        assertThat(created.getConnectionTokenHash()).isEqualTo(TokenHasher.hash(created.getConnectionToken()));
        assertThat(created.getConnectionTokenUsedAt()).isNotNull();
        assertThat(created.getAvatarImagePath()).endsWith(".svg");
    }

    @Test
    void createUser_withBlankUsername_isRejected() {
        assertThatThrownBy(() -> userService.createUser(new User(" ", null, "grid-secret-1")))
                .isInstanceOf(ValidationException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USERNAME_REQUIRED);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createUser_withBlankPassword_isRejected() {
        assertThatThrownBy(() -> userService.createUser(new User("newuser", null, "")))
                .isInstanceOf(ValidationException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PASSWORD_REQUIRED);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createUser_withExistingUsername_isRejected() {
        when(userRepository.findByUsername("taken")).thenReturn(Optional.of(new User()));

        assertThatThrownBy(() -> userService.createUser(new User("taken", null, "grid-secret-1")))
                .isInstanceOf(ValidationException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USERNAME_USED);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void login_withWrongPassword_returnsEmpty() throws Exception {
        when(attemptLimitService.tryAttempt(Action.LOGIN, "testuser", ADDRESS)).thenReturn(true);
        User user = new User("testuser", null, "hashedPassword");
        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashedPassword")).thenReturn(false);

        assertThat(userService.login("testuser", "wrong", ADDRESS)).isEmpty();
        verify(userRepository, never()).save(any(User.class));
        verify(attemptLimitService, never()).reset(any(), any(String[].class));
        // TB-15: a failed login does not change the date of the last login
        assertThat(user.getLastLoginAt()).isNull();
    }

    @Test
    void logout_clearsConnectionToken() {
        User user = new User("testuser", null, "pwd");
        user.setConnectionToken("token-1");
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("token-1"))).thenReturn(Optional.of(user));

        userService.logout("token-1");

        assertThat(user.getConnectionTokenHash()).isNull();
        // TB-16: the date stays, it is the last activity of the account
        assertThat(user.getConnectionTokenUsedAt()).isNotNull();
        verify(userRepository).save(user);
    }

    @Test
    void registerUser_createsAccountAndLinksGuestGames() throws Exception {
        when(attemptLimitService.tryAttempt(Action.REGISTER, ADDRESS)).thenReturn(true);
        User user = new User();
        user.setUsername("newPlayer");
        user.setPassword("grid-secret-1");
        when(userRepository.findByUsername("newPlayer")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("grid-secret-1")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(participationService.linkGuestParticipations(user, "guest-token", "Toto")).thenReturn(2);

        UserService.Registration registration = userService.registerUser(user, "guest-token", "Toto", ADDRESS);

        assertThat(registration.user()).isSameAs(user);
        assertThat(registration.linkedParticipations()).isEqualTo(2);
    }

    @Test
    void registerUser_withInvalidUser_linksNothing() {
        when(attemptLimitService.tryAttempt(Action.REGISTER, ADDRESS)).thenReturn(true);
        User user = new User();
        user.setPassword("grid-secret-1");

        assertThatThrownBy(() -> userService.registerUser(user, "guest-token", "Toto", ADDRESS))
                .isInstanceOf(ValidationException.class);
        verify(participationService, never()).linkGuestParticipations(any(), anyString(), anyString());
    }

    @Test
    void createUser_withWeakPassword_isRejected() {
        // too short, common (any case), same as the username
        for (String weak : List.of("1234567", "PassWord", "azertyuiop", "NewUser-2026")) {
            assertThatThrownBy(() -> userService.createUser(new User("newuser-2026", null, weak)))
                    .isInstanceOfSatisfying(ValidationException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PASSWORD_TOO_WEAK));
        }
        verify(userRepository, never()).save(any(User.class));
    }

    /** TBBUG-018: the frontend sends the password in Base64, the rules are for the password typed by the user. */
    @Test
    void createUser_withWeakPasswordSentInBase64_isRejected() {
        for (String weak : List.of("secret", "password", "Password123", "long-username")) {
            User user = new User();
            user.setUsername("long-username");
            user.setPassword(java.util.Base64.getEncoder().encodeToString(weak.getBytes()));
            assertThatThrownBy(() -> userService.createUser(user))
                    .isInstanceOf(ValidationException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.PASSWORD_TOO_WEAK);
        }
        verify(userRepository, never()).save(any());
    }

    /** TBBUG-021: a password with characters outside of Latin-1 is sent as UTF-8 bytes; its characters are counted. */
    @Test
    void createUser_withShortUtf8Password_isRejected() {
        User user = new User();
        user.setUsername("newuser");
        // 5 characters, 15 bytes
        user.setPassword(java.util.Base64.getEncoder()
                .encodeToString("€€€€€".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThatThrownBy(() -> userService.createUser(user))
                .isInstanceOf(ValidationException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PASSWORD_TOO_WEAK);
    }

    @Test
    void createUser_withPasswordOver72Bytes_isRejected() {
        // "é" is 2 bytes: 37 characters, 74 bytes
        assertThatThrownBy(() -> userService.createUser(new User("newuser", null, "é".repeat(37))))
                .isInstanceOfSatisfying(ValidationException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PASSWORD_TOO_LONG));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createUser_withTooLongUsername_isRejected() {
        assertThatThrownBy(() -> userService.createUser(new User("u".repeat(256), null, "grid-secret-1")))
                .isInstanceOfSatisfying(ValidationException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TEXT_TOO_LONG));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void login_withoutUsernameOrPassword_isEmpty() throws Exception {
        assertThat(userService.login("testuser", null, ADDRESS)).isEmpty();
        assertThat(userService.login(null, "grid-secret-1", ADDRESS)).isEmpty();
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void login_whenBlocked_isRefusedWithoutCheckingThePassword() {
        when(attemptLimitService.tryAttempt(Action.LOGIN, "testuser", ADDRESS)).thenReturn(false);

        assertThatThrownBy(() -> userService.login("testuser", "password", ADDRESS))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS));
        verify(passwordEncoder, never()).matches(any(), any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerUser_whenBlocked_createsNothing() {
        when(attemptLimitService.tryAttempt(Action.REGISTER, ADDRESS)).thenReturn(false);

        assertThatThrownBy(() -> userService.registerUser(new User("newuser", null, "grid-secret-1"), null, null, ADDRESS))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_REGISTER_ATTEMPTS));
        verify(userRepository, never()).save(any(User.class));
    }
}
