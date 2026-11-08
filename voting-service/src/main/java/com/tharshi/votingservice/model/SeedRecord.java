package com.tharshi.votingservice.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.time.Instant;

/**
 * Model layer: remembers that the sample questions were added once.
 * Without it, deleting every question would bring the samples back on the next start.
 */
@Entity
public class SeedRecord {

    @Id
    private String name;

    private Instant seededAt;

    protected SeedRecord() {
    }

    public SeedRecord(String name) {
        this.name = name;
        this.seededAt = Instant.now();
    }
}
