package com.twobingo.repository;

import com.twobingo.model.Grid;
import com.twobingo.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.time.LocalDateTime;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GridRepository extends JpaRepository<Grid, Long> {

    List<Grid> findByCreator(User creator);

    Optional<Grid> findByShareURL(String shareURL);

    long countByCreator(User creator);

    /** Updates only this column, so it cannot undo another change of the grid made at the same moment (TB-16). */
    @Modifying
    @Transactional
    @Query("UPDATE Grid g SET g.lastActivityAt = :at WHERE g.id = :id")
    int updateLastActivityAt(@Param("id") Long id, @Param("at") LocalDateTime at);

    /** Archived grids without activity since a date (TB-16). */
    @Query("SELECT g FROM Grid g WHERE g.isArchived = true AND g.lastActivityAt < :limit ORDER BY g.lastActivityAt, g.id")
    List<Grid> findArchivedInactiveSince(@Param("limit") LocalDateTime limit);

    /** Same rule for one grid. The row is locked until the end of the transaction: nobody can unarchive it meanwhile. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM Grid g WHERE g.id = :id AND g.isArchived = true AND g.lastActivityAt < :limit")
    Optional<Grid> lockIfArchivedInactiveSince(@Param("id") Long id, @Param("limit") LocalDateTime limit);

}
