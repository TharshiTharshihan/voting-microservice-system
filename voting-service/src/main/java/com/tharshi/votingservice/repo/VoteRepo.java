package com.tharshi.votingservice.repo;

import com.tharshi.votingservice.model.Vote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Repo layer: reads and writes the vote table. */
public interface VoteRepo extends JpaRepository<Vote, Long> {

    boolean existsByPollIdAndVoterEmail(Long pollId, String voterEmail);

    List<Vote> findByVoterEmail(String voterEmail);

    @Query("select v.option.id as optionId, count(v) as total from Vote v group by v.option.id")
    List<OptionCount> countVotesByOption();

    @Query("select count(distinct v.voterEmail) from Vote v")
    long countDistinctVoters();

    long countByOptionId(Long optionId);

    @Modifying
    @Query("delete from Vote v where v.poll.id = :pollId")
    int deleteByPollId(@Param("pollId") Long pollId);
}
