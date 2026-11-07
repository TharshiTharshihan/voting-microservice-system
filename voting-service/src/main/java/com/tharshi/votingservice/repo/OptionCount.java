package com.tharshi.votingservice.repo;

/** One row of the vote-count query in VoteRepo. */
public interface OptionCount {

    Long getOptionId();

    Long getTotal();
}
