package com.tharshi.votingservice.repo;

import com.tharshi.votingservice.model.Poll;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Repo layer: reads and writes the poll table. */
public interface PollRepo extends JpaRepository<Poll, Long> {

    @EntityGraph(attributePaths = "options")
    List<Poll> findAllByOrderByIdAsc();
}
