package com.tharshi.votingservice.security;

/** Who a checked token belongs to. */
public record TokenUser(String email, boolean admin) {
}
