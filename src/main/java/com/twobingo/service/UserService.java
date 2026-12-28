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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserService.class);

    private static final int MAX_LOGGED_USERNAME = 100;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private GridRepository gridRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private AttemptLimitService attemptLimitService;

    /** Result of a registration: the new account and the number of linked guest participations. */
    public record Registration(User user, int linkedParticipations) {
    }

    List<String> AVATARS = List.of(
            "butter.svg",
            "coral.svg",
            "lila.svg",
            "mint.svg",
            "peach.svg",
            "sky.svg");

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public Optional<User> getUserById(Long id) {
        return userRepository.findById(id);
    }

    public Optional<User> getUserByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    /** Same as the length of the useraccount.username column. */
    static final int MAX_USERNAME_LENGTH = 255;

    /** Unique constraint on useraccount.username, see changeset 011 (TBBUG-026). */
    static final String USERNAME_UNIQUE_CONSTRAINT = "uk_useraccount_username";

    static final int MIN_PASSWORD_LENGTH = 8;

    /** BCrypt only reads the first 72 bytes, and the encoder refuses a longer password. */
    static final int MAX_PASSWORD_BYTES = 72;

    /** Very common passwords with at least {@link #MIN_PASSWORD_LENGTH} characters, in lower case. */
    static final Set<String> COMMON_PASSWORDS = Set.of(
            "12345678", "123456789", "1234567890", "87654321", "11111111", "00000000", "88888888",
            "password", "password1", "password12", "password123", "passw0rd", "p@ssw0rd", "p@ssword",
            "qwertyui", "qwertyuiop", "qwerty12", "qwerty123", "azertyui", "azertyuiop", "azerty12", "azerty123",
            "1q2w3e4r", "1qaz2wsx", "abcd1234", "abc12345", "iloveyou", "sunshine", "princess", "football",
            "baseball", "superman", "trustno1", "welcome1", "letmein1", "admin123", "motdepasse", "motdepasse1",
            "doudou12", "twobingo");

    /**
     * The frontend sends the password in Base64 (stores/user.js): this is the text that is hashed.
     * The strength rules are for the password typed by the user (TBBUG-018).
     */
    private static String typedPassword(String sentPassword) {
        try {
            byte[] decoded = Base64.getDecoder().decode(sentPassword);
            return new String(decoded, StandardCharsets.ISO_8859_1);
        } catch (IllegalArgumentException e) {
            return sentPassword;
        }
    }

    private static boolean isWeak(String username, String password) {
        return password.length() < MIN_PASSWORD_LENGTH
                || COMMON_PASSWORDS.contains(password.toLowerCase(Locale.ROOT))
                || password.equalsIgnoreCase(username);
    }

    /**
     * Rules for a new password (TB-19), as sent by the frontend. The passwords of existing accounts are not checked.
     */
    static void checkNewPassword(String username, String password) throws ValidationException {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ValidationException(ErrorCode.PASSWORD_TOO_LONG);
        }
        if (isWeak(username, password) || isWeak(username, typedPassword(password))) {
            throw new ValidationException(ErrorCode.PASSWORD_TOO_WEAK);
        }
    }

    public User createUser(User user) throws ValidationException {
        if (user.getUsername() == null || user.getUsername().trim().isEmpty()) {
            throw new ValidationException(ErrorCode.USERNAME_REQUIRED);
        }
        if (user.getPassword() == null || user.getPassword().trim().isEmpty()) {
            throw new ValidationException(ErrorCode.PASSWORD_REQUIRED);
        }
        if (user.getUsername().length() > MAX_USERNAME_LENGTH) {
            throw new ValidationException(ErrorCode.TEXT_TOO_LONG,
                    "Username cannot be longer than " + MAX_USERNAME_LENGTH + " characters");
        }
        checkNewPassword(user.getUsername(), user.getPassword());

        Optional<User> existingUser = userRepository.findByUsername(user.getUsername());
        if (existingUser.isPresent()) {
            throw new ValidationException(ErrorCode.USERNAME_USED);
        }

        String token = UUID.randomUUID().toString();
        user.setConnectionToken(token); // created user is auto connected
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setAvatarImagePath(getRandomAvatar());
        try {
            return userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // another account took the same username between the check above and the insert (TBBUG-026)
            if (isUsernameUniqueViolation(e)) {
                logger.info("A username was taken at the same moment by another registration");
                throw new ValidationException(ErrorCode.USERNAME_USED);
            }
            throw e;
        }
    }

    private static boolean isUsernameUniqueViolation(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.toLowerCase(Locale.ROOT).contains(USERNAME_UNIQUE_CONSTRAINT);
    }

    /**
     * Create the account and link the games this browser played anonymously with the same pseudo (TB-10).
     * Both steps are one transaction: if linking fails, the account is not created, so the user can try again
     * with the same username.
     * The number of registrations from the same client address is limited (TB-24).
     */
    @Transactional(rollbackFor = Exception.class)
    public Registration registerUser(User user, String guestToken, String pseudo, String clientAddress)
            throws ValidationException, TooManyRequestsException {
        if (!attemptLimitService.tryAttempt(Action.REGISTER, clientAddress)) {
            logger.warn("Registration blocked from {}: too many attempts", clientAddress);
            throw new TooManyRequestsException(ErrorCode.TOO_MANY_REGISTER_ATTEMPTS);
        }
        User createdUser = createUser(user);
        int linked = participationService.linkGuestParticipations(createdUser, guestToken, pseudo);
        return new Registration(createdUser, linked);
    }

    public User updateUser(Long id, User userDetails) {
        Optional<User> existingUser = userRepository.findById(id);
        if (existingUser.isPresent()) {
            User user = existingUser.get();
            user.setUsername(userDetails.getUsername());
            user.setAvatarImagePath(userDetails.getAvatarImagePath());
            // the password is changed only when a new one is given, and it is always hashed
            if (userDetails.getPassword() != null && !userDetails.getPassword().trim().isEmpty()) {
                user.setPassword(passwordEncoder.encode(userDetails.getPassword()));
            }
            return userRepository.save(user);
        }
        throw new RuntimeException("User not found with id: " + id);
    }

    public void deleteUser(Long id) {
        userRepository.deleteById(id);
    }

    // delete many users by ids
    public void deleteUsers(List<Long> ids) {
        List<User> usersToDelete = userRepository.findAllById(ids);
        userRepository.deleteAll(usersToDelete);
    }

    public List<Grid> getCreatedGrids(User user) {
        return gridRepository.findByCreator(user);
    }

    public List<Grid> getParticipatingGrids(User user) {
        List<Participation> participations = participationRepository.findByUseraccount(user);
        return participations.stream()
                .map(Participation::getGrid)
                .filter(grid -> grid != null)
                .collect(Collectors.toList());
    }

    /**
     * Log in from a client address. After too many failures for this username and address, the login is refused
     * for a while, also with the right password (TB-24, see {@link AttemptLimitService}).
     */
    public Optional<User> login(String username, String password, String clientAddress)
            throws TooManyRequestsException {
        // the password encoder throws on a null password: answer "wrong credentials", not an error 500
        if (username == null || password == null) {
            return Optional.empty();
        }
        if (!attemptLimitService.tryAttempt(Action.LOGIN, username, clientAddress)) {
            logger.warn("Login blocked for username '{}' from {}: too many failures", forLog(username), clientAddress);
            throw new TooManyRequestsException(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);
        }
        Optional<User> userOpt = getUserByUsername(username);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (passwordEncoder.matches(password, user.getPassword())) {
                attemptLimitService.reset(Action.LOGIN, username, clientAddress);
                String token = UUID.randomUUID().toString();
                user.setConnectionToken(token);
                user.setLastLoginAt(java.time.LocalDateTime.now());
                userRepository.save(user);
                return Optional.of(user);
            }
        }
        logger.warn("Failed login for username '{}' from {}", forLog(username), clientAddress);
        return Optional.empty();
    }

    /** A username sent by an unknown client: without line breaks (fake log lines), and not too long. */
    private static String forLog(String username) {
        String text = username.replaceAll("[\\p{Cntrl}\\u0085\\u2028\\u2029]", "_");
        return text.length() > MAX_LOGGED_USERNAME ? text.substring(0, MAX_LOGGED_USERNAME) + "..." : text;
    }

    // logout method to invalidate the token
    public void logout(String token) {
        Optional<User> userOpt = userRepository.findByConnectionTokenHash(TokenHasher.hash(token));
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            user.setConnectionToken(null);
            userRepository.save(user);
        }
    }

    private String getRandomAvatar() {
        int index = (int) (Math.random() * AVATARS.size());
        return AVATARS.get(index);
    }
}
