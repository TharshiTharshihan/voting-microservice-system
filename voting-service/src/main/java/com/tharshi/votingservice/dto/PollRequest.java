package com.tharshi.votingservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** A question the admin adds or edits. The note is optional. */
public record PollRequest(
        @NotBlank(message = "Enter the question.")
        @Size(max = 200, message = "Keep the question under 200 characters.")
        String question,

        @Size(max = 200, message = "Keep the note under 200 characters.")
        String note,

        @NotNull(message = "Add at least 2 options.")
        @Size(min = 2, max = 10, message = "A question needs 2 to 10 options.")
        List<@NotNull(message = "Options can't be empty.") @Valid OptionRequest> options) {
}
