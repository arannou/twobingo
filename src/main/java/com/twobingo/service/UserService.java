package com.twobingo.service;

import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.Grid;
import com.twobingo.model.Participation;
import com.twobingo.model.User;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserService {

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

    public Optional<User> getUserByConnectionToken(String token) {
        return userRepository.findByConnectionToken(token);
    }

    public User createUser(User user) throws ValidationException {
        if (user.getUsername() == null || user.getUsername().trim().isEmpty()) {
            throw new ValidationException(ErrorCode.USERNAME_REQUIRED);
        }
        if (user.getPassword() == null || user.getPassword().trim().isEmpty()) {
            throw new ValidationException(ErrorCode.PASSWORD_REQUIRED);
        }

        Optional<User> existingUser = userRepository.findByUsername(user.getUsername());
        if (existingUser.isPresent()) {
            throw new ValidationException(ErrorCode.USERNAME_USED);
        }

        String token = UUID.randomUUID().toString();
        user.setConnectionToken(token); // created user is auto connected
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setAvatarImagePath(getRandomAvatar());
        return userRepository.save(user);
    }

    /**
     * Create the account and link the games this browser played anonymously with the same pseudo (TB-10).
     * Both steps are one transaction: if linking fails, the account is not created, so the user can try again
     * with the same username.
     */
    @Transactional(rollbackFor = Exception.class)
    public Registration registerUser(User user, String guestToken, String pseudo) throws ValidationException {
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

    /** Find all users created more that 2 years ago with no participations */
    public List<User> getInactiveUsers() {
        java.time.LocalDateTime twoYearsAgo = java.time.LocalDateTime.now().minusYears(2);
        List<User> oldUsers = userRepository.findByCreatedAtBefore(twoYearsAgo);
        List<Participation> theirParticipations = participationRepository.findByUseraccountIn(oldUsers);
        // if no participations, then they are inactive
        return oldUsers.stream()
                .filter(user -> theirParticipations.stream().noneMatch(p -> p.getUser().equals(user)))
                .collect(Collectors.toList());

    }

    public Optional<User> login(String username, String password) {
        Optional<User> userOpt = getUserByUsername(username);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (passwordEncoder.matches(password, user.getPassword())) {
                String token = UUID.randomUUID().toString();
                user.setConnectionToken(token);
                user.setLastLoginAt(java.time.LocalDateTime.now());
                userRepository.save(user);
                return Optional.of(user);
            }
        }
        return Optional.empty();
    }

    // logout method to invalidate the token
    public void logout(String token) {
        Optional<User> userOpt = getUserByConnectionToken(token);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            user.setConnectionToken(null);
            userRepository.save(user);
        }
    }

    // validateToken
    public Optional<User> validateToken(String token) {
        Optional<User> userOpt = getUserByConnectionToken(token);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (token.equals(user.getConnectionToken())) {
                return userOpt;
            } else {
                user.setConnectionToken(null);
                userRepository.save(user);
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private String getRandomAvatar() {
        int index = (int) (Math.random() * AVATARS.size());
        return AVATARS.get(index);
    }
}
