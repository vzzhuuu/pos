package com.vince.pos.pharmacy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompositionRepository extends JpaRepository<Composition, Long> {
    Optional<Composition> findByNameIgnoreCase(String name);

    List<Composition> findAllByOrderByNameAsc();

    List<Composition> findByActiveTrueOrderByNameAsc();
}