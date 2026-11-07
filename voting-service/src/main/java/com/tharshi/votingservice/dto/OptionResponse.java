package com.tharshi.votingservice.dto;

/** votes and percent stay null until the voter has voted, so results can't sway the vote. */
public record OptionResponse(Long id, String label, Long votes, Integer percent) {
}
