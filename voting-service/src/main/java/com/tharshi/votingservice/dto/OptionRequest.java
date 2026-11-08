package com.tharshi.votingservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** id is the existing option's id when editing, and null for a new option. */
public record OptionRequest(
        Long id,

        @NotBlank(message = "Options can't be empty.")
        @Size(max = 100, message = "Keep each option under 100 characters.")
        String label) {
}
