package com.twobingo.service;

import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.User;
import com.twobingo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

/**
 * The admin account (TB-16). Its username and password only come from TWOBINGO_ADMIN_USERNAME and
 * TWOBINGO_ADMIN_PASSWORD. It is created or updated before the application accepts requests; a wrong setting stops
 * the application. The password is never logged, also not in the error messages.
 */
@Service
public class AdminAccountService implements SmartInitializingSingleton {

    private static final Logger logger = LoggerFactory.getLogger(AdminAccountService.class);

    private static final String AVATAR = "sky.svg";

    /** Not a BCrypt hash: no password matches it. */
    static final String NO_PASSWORD = "disabled";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;
    private final String username;
    private final String password;

    public AdminAccountService(UserRepository userRepository, PasswordEncoder passwordEncoder, Environment environment,
            @Value("${twobingo.admin.username}") String username,
            @Value("${twobingo.admin.password}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
        this.username = username;
        this.password = password;
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean configured = !username.isBlank() && !password.isBlank();
        if (configured) {
            saveAdmin();
        } else if (!username.isBlank() || !password.isBlank()) {
            logger.warn("No admin account: set both TWOBINGO_ADMIN_USERNAME and TWOBINGO_ADMIN_PASSWORD");
        }
        // an account that was the admin with older settings
        for (User admin : userRepository.findByAdminTrue()) {
            if (!configured || !username.equals(admin.getUsername())) {
                disable(admin);
            }
        }
    }

    private void saveAdmin() {
        String sentPassword = checkSettings();
        Optional<User> existing = userRepository.findByUsername(username);
        if (existing.isPresent() && !existing.get().isAdmin()) {
            throw new IllegalStateException(
                    "TWOBINGO_ADMIN_USERNAME is the username of a normal user: choose another one");
        }
        User admin = existing.orElseGet(() -> new User(username, AVATAR, null));
        if (existing.isPresent() && passwordEncoder.matches(sentPassword, admin.getPassword())) {
            return;
        }
        admin.setAdmin(true);
        admin.setPassword(passwordEncoder.encode(sentPassword));
        // a new password closes the open session
        admin.setConnectionToken(null);
        userRepository.save(admin);
        logger.info("Admin account {}", existing.isPresent() ? "updated: new password" : "created");
    }

    /** The password as the login page sends it: in Base64, see UserService.typedPassword. */
    private String checkSettings() {
        if (username.length() > UserService.MAX_USERNAME_LENGTH) {
            throw new IllegalStateException("TWOBINGO_ADMIN_USERNAME is too long");
        }
        if (!StandardCharsets.ISO_8859_1.newEncoder().canEncode(password)) {
            throw new IllegalStateException(
                    "TWOBINGO_ADMIN_PASSWORD has a character that is not accepted: use Latin-1 characters only");
        }
        String sentPassword = Base64.getEncoder().encodeToString(password.getBytes(StandardCharsets.ISO_8859_1));
        // the tests use admin / admin (decision 2026-12-23)
        if (!environment.acceptsProfiles(Profiles.of("test"))) {
            try {
                UserService.checkNewPassword(username, sentPassword);
            } catch (ValidationException e) {
                throw new IllegalStateException("TWOBINGO_ADMIN_PASSWORD is refused: " + e.getMessage());
            }
        }
        return sentPassword;
    }

    /**
     * Nobody can log in with this account any more. It keeps its admin mark: a normal user with this username would
     * stop the application if the same setting comes back.
     */
    private void disable(User admin) {
        if (admin.getConnectionTokenHash() == null && admin.getPassword().equals(NO_PASSWORD)) {
            return;
        }
        admin.setPassword(NO_PASSWORD);
        admin.setConnectionToken(null);
        userRepository.save(admin);
        logger.info("Old admin account (user {}) disabled", admin.getId());
    }
}
