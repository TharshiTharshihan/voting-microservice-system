package com.tharshi.authservice.dto;

/** The admin account is never part of this count. */
public record AdminStatsResponse(long registeredUsers) {
}
