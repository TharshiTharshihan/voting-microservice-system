package com.tharshi.votingservice.controller;

import com.tharshi.votingservice.dto.AdminStatsResponse;
import com.tharshi.votingservice.exception.ApiException;
import com.tharshi.votingservice.security.AuthInterceptor;
import com.tharshi.votingservice.service.PollService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Controller layer: the admin panel reads the vote totals from here. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final PollService pollService;

    public AdminController(PollService pollService) {
        this.pollService = pollService;
    }

    @GetMapping("/stats")
    public AdminStatsResponse stats(@RequestAttribute(AuthInterceptor.IS_ADMIN) boolean admin) {
        if (!admin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the admin can see this.");
        }
        return pollService.adminStats();
    }
}
