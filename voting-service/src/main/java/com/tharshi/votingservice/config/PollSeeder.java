package com.tharshi.votingservice.config;

import com.tharshi.votingservice.model.Poll;
import com.tharshi.votingservice.model.SeedRecord;
import com.tharshi.votingservice.repo.PollRepo;
import com.tharshi.votingservice.repo.SeedRecordRepo;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Adds the four sample polls the first time the service starts on an empty database.
 * It only ever runs once, so deleting every question in the admin panel doesn't bring them back.
 */
@Component
public class PollSeeder implements CommandLineRunner {

    private static final String SAMPLE_POLLS = "sample-polls";

    private final PollRepo pollRepo;
    private final SeedRecordRepo seedRecordRepo;

    public PollSeeder(PollRepo pollRepo, SeedRecordRepo seedRecordRepo) {
        this.pollRepo = pollRepo;
        this.seedRecordRepo = seedRecordRepo;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (seedRecordRepo.existsById(SAMPLE_POLLS)) {
            return;
        }
        // A database from before this record existed already has its polls, so it's only marked.
        if (pollRepo.count() == 0) {
            seedSamplePolls();
        }
        seedRecordRepo.save(new SeedRecord(SAMPLE_POLLS));
    }

    private void seedSamplePolls() {
        pollRepo.saveAll(List.of(
                new Poll("What's the most popular programming language?",
                        "Not the one you think is best. The one you see everywhere.",
                        List.of("Python", "Java", "C++", "JavaScript", "Go", "Rust")),
                new Poll("Which frontend framework is the best?",
                        "Pick the one you'd choose for your next project.",
                        List.of("React", "Vue", "Angular", "Svelte")),
                new Poll("What's your favourite database?",
                        "Whatever you reach for first when a project needs one.",
                        List.of("PostgreSQL", "MySQL", "MongoDB", "SQLite")),
                new Poll("Which code editor is the best?",
                        "The one that's open on your screen right now counts.",
                        List.of("VS Code", "IntelliJ IDEA", "Vim", "Cursor"))));
    }
}
