package com.tharshi.votingservice.dto;

import jakarta.validation.constraints.NotNull;

public record VoteRequest(@NotNull(message = "Choose an option first.") Long optionId) {
}
