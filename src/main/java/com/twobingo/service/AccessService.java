package com.twobingo.service;

import com.twobingo.exceptions.AuthException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Finds who is behind a token. A token is either the connection token of a registered user,
 * or the guest token of an anonymous player (TB-10).
 */
@Service
public class AccessService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final UserRepository userRepository;
    private final ParticipationRepository participationRepository;

    public AccessService(UserRepository userRepository, ParticipationRepository participationRepository) {
        this.userRepository = userRepository;
        this.participationRepository = participationRepository;
    }

    /** Resolve a raw token (without the "Bearer " prefix). Empty if the token is unknown. */
    public Optional<Requester> resolveToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Optional<Requester> user = userRepository.findByConnectionToken(token)
                .filter(u -> token.equals(u.getConnectionToken()))
                .map(Requester::ofUser);
        if (user.isPresent()) {
            return user;
        }
        if (participationRepository.existsByGuestToken(token)) {
            return Optional.of(Requester.ofGuest(token));
        }
        return Optional.empty();
    }

    /** Resolve an Authorization header ("Bearer <token>"). */
    public Requester resolveHeader(String authorizationHeader) throws AuthException {
        return resolveToken(stripBearer(authorizationHeader))
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_TOKEN));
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
