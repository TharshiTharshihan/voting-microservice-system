package com.tharshi.votingservice.dto;

import java.util.List;

/** myOptionId is null until this voter has voted in the poll. */
public record PollResponse(Long id,
                           String question,
                           String note,
                           long totalVotes,
                           Long myOptionId,
                           List<OptionResponse> options) {
}
