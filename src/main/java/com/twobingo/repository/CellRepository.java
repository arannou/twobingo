package com.twobingo.repository;

import com.twobingo.model.Cell;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CellRepository extends JpaRepository<Cell, Long> {

    List<Cell> findByGrid_Id(Long gridId);

    /** Number of checked cells of a grid (TB-21 completion detection). */
    long countByGrid_IdAndIsCheckedTrue(Long gridId);

}