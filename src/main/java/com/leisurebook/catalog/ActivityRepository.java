package com.leisurebook.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ActivityRepository extends JpaRepository<Activity, Long> {

    // SELECT * FROM activities WHERE active = true ORDER BY id
    List<Activity> findByActiveTrueOrderByIdAsc();

    // SELECT * FROM activities WHERE id = ? AND active = true
    Optional<Activity> findByIdAndActiveTrue(Long id);
}
