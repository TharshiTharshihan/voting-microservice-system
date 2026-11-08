package com.tharshi.votingservice.controller;

import com.tharshi.votingservice.dto.PollResponse;
import com.tharshi.votingservice.dto.VoteRequest;
import com.tharshi.votingservice.exception.ApiException;
import com.tharshi.votingservice.security.AuthInterceptor;
import com.tharshi.votingservice.service.PollService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller layer: receives the HTTP request and passes the work to the service.
 * The voter's email comes from the checked token, never from the request body,
 * so a user can't vote as someone else.
 */
@RestController
@RequestMapping("/api/polls")
public class PollController {

    private final PollService pollService;

    public PollController(PollService pollService) {
        this.pollService = pollService;
    }

    @GetMapping
    public List<PollResponse> listPolls(@RequestAttribute(AuthInterceptor.VOTER_EMAIL) String voterEmail) {
        return pollService.listPolls(voterEmail);
    }

    @PostMapping("/{pollId}/votes")
    @ResponseStatus(HttpStatus.CREATED)
    public PollResponse castVote(@PathVariable Long pollId,
                                 @Valid @RequestBody VoteRequest request,
                                 @RequestAttribute(AuthInterceptor.VOTER_EMAIL) String voterEmail,
                                 @RequestAttribute(AuthInterceptor.IS_ADMIN) boolean admin) {
        // The admin login is public, so letting it vote would add votes anyone could cast.
        if (admin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "The admin account can't vote.");
        }
        return pollService.castVote(pollId, request.optionId(), voterEmail);
    }
}
