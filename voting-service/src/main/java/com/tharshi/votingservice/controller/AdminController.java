package com.tharshi.votingservice.controller;

import com.tharshi.votingservice.dto.AdminStatsResponse;
import com.tharshi.votingservice.dto.PollRequest;
import com.tharshi.votingservice.exception.ApiException;
import com.tharshi.votingservice.security.AuthInterceptor;
import com.tharshi.votingservice.security.SuperPasswordGuard;
import com.tharshi.votingservice.service.AdminPollService;
import com.tharshi.votingservice.service.PollService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Controller layer: the admin panel.
 * Reading the totals only needs the admin login. Changing questions also needs the
 * super password, checked here on every request, because the admin login is public.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    public static final String SUPER_PASSWORD_HEADER = "X-Super-Password";

    private final PollService pollService;
    private final AdminPollService adminPollService;
    private final SuperPasswordGuard superPasswordGuard;

    public AdminController(PollService pollService,
                           AdminPollService adminPollService,
                           SuperPasswordGuard superPasswordGuard) {
        this.pollService = pollService;
        this.adminPollService = adminPollService;
        this.superPasswordGuard = superPasswordGuard;
    }

    @GetMapping("/stats")
    public AdminStatsResponse stats(@RequestAttribute(AuthInterceptor.IS_ADMIN) boolean admin) {
        requireAdmin(admin);
        return pollService.adminStats();
    }

    /** Lets the panel check the password before showing the question form. */
    @PostMapping("/super-password/check")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkSuperPassword(@RequestAttribute(AuthInterceptor.IS_ADMIN) boolean admin,
                                   @RequestHeader(value = SUPER_PASSWORD_HEADER, required = false) String superPassword) {
        requireAdminAndSuperPassword(admin, superPassword);
    }

    @PostMapping("/polls")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> createPoll(@RequestAttribute(AuthInterceptor.IS_ADMIN) boolean admin,
                                        @RequestHeader(value = SUPER_PASSWORD_HEADER, required = false) String superPassword,
                                        @Valid @RequestBody PollRequest request) {
        requireAdminAndSuperPassword(admin, superPassword);
        return Map.of("id", adminPollService.create(request));
    }

    @PutMapping("/polls/{pollId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updatePoll(@PathVariable Long pollId,
                           @RequestAttribute(AuthInterceptor.IS_ADMIN) boolean admin,
                           @RequestHeader(value = SUPER_PASSWORD_HEADER, required = false) String superPassword,
                           @Valid @RequestBody PollRequest request) {
        requireAdminAndSuperPassword(admin, superPassword);
        adminPollService.update(pollId, request);
    }

    @DeleteMapping("/polls/{pollId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePoll(@PathVariable Long pollId,
                           @RequestAttribute(AuthInterceptor.IS_ADMIN) boolean admin,
                           @RequestHeader(value = SUPER_PASSWORD_HEADER, required = false) String superPassword) {
        requireAdminAndSuperPassword(admin, superPassword);
        adminPollService.delete(pollId);
    }

    private void requireAdmin(boolean admin) {
        if (!admin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the admin can see this.");
        }
    }

    private void requireAdminAndSuperPassword(boolean admin, String superPassword) {
        requireAdmin(admin);
        superPasswordGuard.check(superPassword);
    }
}
