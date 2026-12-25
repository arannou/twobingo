package com.twobingo.service;

import com.twobingo.exceptions.AuthException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.model.TokenHasher;
import com.twobingo.model.User;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Finds who is behind a token. A token is either the connection token of a registered user,
 * or the guest token of an anonymous player (TB-10). The database only has the hashes of the tokens (TB-24).
 */
@Service
public class AccessService {

    /** A connection token expires after this time without use (TB-24). A guest token never expires. */
    static final Duration TOKEN_LIFETIME = Duration.ofDays(30);

    /** The date of the last use is saved at most once per hour, to avoid a database write for each request. */
    static final Duration LAST_USE_PRECISION = Duration.ofHours(1);

    private static final String BEARER_PREFIX = "Bearer ";

    private final UserRepository userRepository;
    private final ParticipationRepository participationRepository;
    private final Clock clock;

    public AccessService(UserRepository userRepository, ParticipationRepository participationRepository,
            Clock clock) {
        this.userRepository = userRepository;
        this.participationRepository = participationRepository;
        this.clock = clock;
    }

    /** Resolve a raw token (without the "Bearer " prefix). Empty if the token is unknown or expired. */
    public Optional<Requester> resolveToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String tokenHash = TokenHasher.hash(token);
        Optional<User> user = userRepository.findByConnectionTokenHash(tokenHash);
        if (user.isPresent()) {
            return user.filter(this::useConnectionToken).map(Requester::ofUser);
        }
        if (participationRepository.existsByGuestTokenHash(tokenHash)) {
            return Optional.of(Requester.ofGuest(tokenHash));
        }
        return Optional.empty();
    }

    /** False if the connection token of this user is expired; else its lifetime starts again. */
    private boolean useConnectionToken(User user) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime lastUse = user.getConnectionTokenUsedAt();
        if (lastUse == null || !now.isBefore(lastUse.plus(TOKEN_LIFETIME))) {
            return false;
        }
        if (!now.isBefore(lastUse.plus(LAST_USE_PRECISION))) {
            userRepository.updateConnectionTokenUsedAt(user.getConnectionTokenHash(), now);
        }
        return true;
    }

    /** Resolve an Authorization header ("Bearer <token>"). */
    public Requester resolveHeader(String authorizationHeader) throws AuthException {
        return resolveToken(stripBearer(authorizationHeader))
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_TOKEN));
    }

    /** Resolve the Authorization header of an administration request (TB-16): only the admin account is accepted. */
    public User resolveAdmin(String authorizationHeader) throws AuthException, ForbiddenException {
        Requester requester = resolveHeader(authorizationHeader);
        if (requester.isGuest() || !requester.user().isAdmin()) {
            throw new ForbiddenException(ErrorCode.ADMIN_ONLY);
        }
        return requester.user();
    }

    public static String stripBearer(String authorizationHeader) {
        if (authorizationHeader == null) {
            return null;
        }
        return authorizationHeader.startsWith(BEARER_PREFIX)
                ? authorizationHeader.substring(BEARER_PREFIX.length())
                : authorizationHeader;
    }
}
