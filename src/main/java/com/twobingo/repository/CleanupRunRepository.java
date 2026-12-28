package com.twobingo.repository;

import com.twobingo.model.CleanupRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface CleanupRunRepository extends JpaRepository<CleanupRun, Long> {

    Optional<CleanupRun> findFirstByOrderByRunAtDescIdDesc();

    boolean existsByAutomaticTrueAndRunAtGreaterThanEqual(LocalDateTime date);

}
