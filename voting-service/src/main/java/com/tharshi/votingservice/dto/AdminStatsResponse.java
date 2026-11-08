package com.tharshi.votingservice.dto;

import java.util.List;

/** Totals only. Voters' emails stay out of this because the admin login is public. */
public record AdminStatsResponse(long peopleVoted, long totalVotes, List<PollResponse> polls) {
}
