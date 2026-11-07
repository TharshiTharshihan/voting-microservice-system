package com.tharshi.votingservice.config;

import com.tharshi.votingservice.model.Poll;
import com.tharshi.votingservice.repo.PollRepo;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/** Adds the four polls the first time the service starts on an empty database. */
@Component
public class PollSeeder implements CommandLineRunner {

    private final PollRepo pollRepo;

    public PollSeeder(PollRepo pollRepo) {
        this.pollRepo = pollRepo;
    }

    @Override
    public void run(String... args) {
        if (pollRepo.count() > 0) {
            return;
        }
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
