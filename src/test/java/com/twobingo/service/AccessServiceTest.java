package com.twobingo.service;

import com.twobingo.exceptions.AuthException;
import com.twobingo.model.User;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @InjectMocks
    private AccessService accessService;

    @Test
    void resolveToken_userToken_returnsTheUser() {
        User user = new User();
        user.setConnectionToken("user-token");
        when(userRepository.findByConnectionToken("user-token")).thenReturn(Optional.of(user));

        Requester requester = accessService.resolveToken("user-token").orElseThrow();

        assertThat(requester.isGuest()).isFalse();
        assertThat(requester.user()).isSameAs(user);
    }

    @Test
    void resolveToken_guestToken_returnsAGuest() {
        when(userRepository.findByConnectionToken("guest-token")).thenReturn(Optional.empty());
        when(participationRepository.existsByGuestToken("guest-token")).thenReturn(true);

        Requester requester = accessService.resolveToken("guest-token").orElseThrow();

        assertThat(requester.isGuest()).isTrue();
        assertThat(requester.guestToken()).isEqualTo("guest-token");
    }

    @Test
    void resolveToken_unknownOrBlank_isEmpty() {
        when(userRepository.findByConnectionToken("unknown")).thenReturn(Optional.empty());
        when(participationRepository.existsByGuestToken("unknown")).thenReturn(false);

        assertThat(accessService.resolveToken("unknown")).isEmpty();
        assertThat(accessService.resolveToken(" ")).isEmpty();
        assertThat(accessService.resolveToken(null)).isEmpty();
    }

    @Test
    void resolveHeader_stripsBearerPrefixOrThrows() throws Exception {
        User user = new User();
        user.setConnectionToken("user-token");
        when(userRepository.findByConnectionToken("user-token")).thenReturn(Optional.of(user));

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
}
