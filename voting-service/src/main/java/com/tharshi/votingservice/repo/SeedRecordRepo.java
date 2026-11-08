package com.tharshi.votingservice.repo;

import com.tharshi.votingservice.model.SeedRecord;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repo layer: reads and writes the seed_record table. */
public interface SeedRecordRepo extends JpaRepository<SeedRecord, String> {
}
