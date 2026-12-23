package com.twobingo.repository;

import com.twobingo.model.Grid;
import com.twobingo.model.Participation;
import com.twobingo.model.ParticipationStatus;
import com.twobingo.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ParticipationRepository extends JpaRepository<Participation, Long> {

    List<Participation> findByGrid(Grid grid);

    List<Participation> findByGridAndStatus(Grid grid, ParticipationStatus status);

    Optional<Participation> findFirstByGridAndUseraccount(Grid grid, User user);

    long countByGrid(Grid grid);

    List<Participation> findByUseraccount(User user);

    List<Participation> findByUseraccountIn(List<User> oldUsers);

    // anonymous players (TB-10)

    boolean existsByGuestTokenHash(String guestTokenHash);

    List<Participation> findByGuestTokenHash(String guestTokenHash);

    Optional<Participation> findFirstByGridAndGuestTokenHash(Grid grid, String guestTokenHash);

    /** The pseudo key is the pseudo in lower case, see {@link Participation#toPseudoKey(String)} (TBBUG-013). */
    boolean existsByGridAndPseudoKey(Grid grid, String pseudoKey);

}
