package com.twobingo.service;

import com.twobingo.exceptions.AuthException;
import com.twobingo.model.TokenHasher;
import com.twobingo.model.User;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ParticipationRepository participationRepository;

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 23, 12, 0);

    private AccessService accessService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        accessService = new AccessService(userRepository, participationRepository, clock);
    }

    private static User userWithToken(LocalDateTime lastUse) {
        User user = new User();
        user.setConnectionToken("user-token");
        user.setConnectionTokenUsedAt(lastUse);
        return user;
    }

    @Test
    void resolveToken_userToken_returnsTheUser() {
        User user = userWithToken(NOW);
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("user-token"))).thenReturn(Optional.of(user));

        Requester requester = accessService.resolveToken("user-token").orElseThrow();

        assertThat(requester.isGuest()).isFalse();
        assertThat(requester.user()).isSameAs(user);
    }

    @Test
    void resolveToken_guestToken_returnsAGuest() {
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("guest-token"))).thenReturn(Optional.empty());
        when(participationRepository.existsByGuestTokenHash(TokenHasher.hash("guest-token"))).thenReturn(true);

        Requester requester = accessService.resolveToken("guest-token").orElseThrow();

        assertThat(requester.isGuest()).isTrue();
        assertThat(requester.guestTokenHash()).isEqualTo(TokenHasher.hash("guest-token"));
    }

    @Test
    void resolveToken_unknownOrBlank_isEmpty() {
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("unknown"))).thenReturn(Optional.empty());
        when(participationRepository.existsByGuestTokenHash(TokenHasher.hash("unknown"))).thenReturn(false);

        assertThat(accessService.resolveToken("unknown")).isEmpty();
        assertThat(accessService.resolveToken(" ")).isEmpty();
        assertThat(accessService.resolveToken(null)).isEmpty();
    }

    @Test
    void resolveHeader_stripsBearerPrefixOrThrows() throws Exception {
        User user = userWithToken(NOW);
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("user-token"))).thenReturn(Optional.of(user));

        assertThat(accessService.resolveHeader("Bearer user-token").user()).isSameAs(user);
        assertThatThrownBy(() -> accessService.resolveHeader(null)).isInstanceOf(AuthException.class);
    }

    @Test
    void stripBearer_keepsTokenWithoutPrefix() {
        assertThat(AccessService.stripBearer("Bearer abc")).isEqualTo("abc");
        assertThat(AccessService.stripBearer("abc")).isEqualTo("abc");
        assertThat(AccessService.stripBearer(null)).isNull();
        verifyNoInteractions(userRepository, participationRepository);
    }

    @Test
    void resolveToken_unusedFor30Days_isExpired() {
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("user-token")))
                .thenReturn(Optional.of(userWithToken(NOW.minusDays(30))))
                .thenReturn(Optional.of(userWithToken(null)));

        assertThat(accessService.resolveToken("user-token")).isEmpty();
        assertThat(accessService.resolveToken("user-token")).as("no date of last use").isEmpty();
        verify(userRepository, never()).updateConnectionTokenUsedAt(anyString(), any());
    }

    @Test
    void resolveToken_usedBefore30Days_extendsTheLifetime() {
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("user-token")))
                .thenReturn(Optional.of(userWithToken(NOW.minusDays(30).plusSeconds(1))));

        assertThat(accessService.resolveToken("user-token")).isPresent();
        verify(userRepository).updateConnectionTokenUsedAt(TokenHasher.hash("user-token"), NOW);
    }

    @Test
    void resolveToken_usedLessThanOneHourAgo_doesNotWrite() {
        when(userRepository.findByConnectionTokenHash(TokenHasher.hash("user-token")))
                .thenReturn(Optional.of(userWithToken(NOW.minusMinutes(59))));

        assertThat(accessService.resolveToken("user-token")).isPresent();
        verify(userRepository, never()).updateConnectionTokenUsedAt(anyString(), any());
    }
}
