package com.twobingo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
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

    String INACTIVE = "u.admin = false AND u.createdAt < :limit"
            + " AND (u.lastLoginAt IS NULL OR u.lastLoginAt < :limit)"
            + " AND (u.connectionTokenUsedAt IS NULL OR u.connectionTokenUsedAt < :limit)";

    Optional<User> findByUsername(String username);

    List<User> findByAdminTrue();

    /**
     * Accounts without activity since a date (TB-16): no creation, login or use of the session after it.
     * The admin accounts are never returned, nor an account without a creation date.
     */
    @Query("SELECT u FROM User u WHERE " + INACTIVE + " ORDER BY u.createdAt, u.id")
    List<User> findInactiveSince(@Param("limit") LocalDateTime limit);

    /** Same rule for one account. The row is locked until the end of the transaction: a login must wait. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id AND " + INACTIVE)
    Optional<User> lockIfInactiveSince(@Param("id") Long id, @Param("limit") LocalDateTime limit);

    Optional<User> findByConnectionTokenHash(String tokenHash);

    /** Updates only this column, so it cannot restore a token closed by a logout or a login at the same moment. */
    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.connectionTokenUsedAt = :usedAt WHERE u.connectionTokenHash = :tokenHash")
    int updateConnectionTokenUsedAt(@Param("tokenHash") String tokenHash, @Param("usedAt") LocalDateTime usedAt);

}
