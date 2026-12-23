package com.twobingo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.twobingo.model.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    /** Find old users */
    List<User> findByCreatedAtBefore(java.time.LocalDateTime date);

    Optional<User> findByConnectionTokenHash(String tokenHash);

    /** Updates only this column, so it cannot restore a token closed by a logout or a login at the same moment. */
    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.connectionTokenUsedAt = :usedAt WHERE u.connectionTokenHash = :tokenHash")
    int updateConnectionTokenUsedAt(@Param("tokenHash") String tokenHash, @Param("usedAt") LocalDateTime usedAt);

}
