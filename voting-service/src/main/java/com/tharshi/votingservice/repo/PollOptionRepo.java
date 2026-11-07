package com.tharshi.votingservice.repo;

import com.tharshi.votingservice.model.PollOption;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Repo layer: reads and writes the poll_option table. */
public interface PollOptionRepo extends JpaRepository<PollOption, Long> {

    Optional<PollOption> findByIdAndPollId(Long id, Long pollId);
}
