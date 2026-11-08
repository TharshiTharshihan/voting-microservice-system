package com.tharshi.votingservice;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.tharshi.votingservice.model.Poll;
import com.tharshi.votingservice.repo.PollRepo;
import com.tharshi.votingservice.repo.VoteRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class VotingFlowTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-1234";

    @Autowired
    MockMvc mvc;

    @Autowired
    PollRepo pollRepo;

    @Autowired
    VoteRepo voteRepo;

    @Autowired
    TransactionTemplate transactions;

    Long pollId;
    Long otherPollId;
    Long firstOptionId;
    Long secondOptionId;
    Long otherPollOptionId;

    @BeforeEach
    void loadPollsAndClearVotes() {
        voteRepo.deleteAll();
        transactions.executeWithoutResult(status -> {
            List<Poll> polls = pollRepo.findAllByOrderByIdAsc();
            pollId = polls.get(0).getId();
            otherPollId = polls.get(1).getId();
            firstOptionId = polls.get(0).getOptions().get(0).getId();
            secondOptionId = polls.get(0).getOptions().get(1).getId();
            otherPollOptionId = polls.get(1).getOptions().get(0).getId();
        });
    }

    private static String token(String email, String secret, Duration lifetime) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("auth-service")
                .subject(email)
                .expirationTime(Date.from(now.plus(lifetime)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    private static String bearer(String email) throws Exception {
        return "Bearer " + token(email, SECRET, Duration.ofMinutes(5));
    }

    private ResultActions vote(String email, Long poll, Long option) throws Exception {
        return mvc.perform(post("/api/polls/" + poll + "/votes")
                .header("Authorization", bearer(email))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"optionId\":" + option + "}"));
    }

    @Test
    void theFourPollsAreSeededInOrder() throws Exception {
        mvc.perform(get("/api/polls").header("Authorization", bearer("a@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].options.length()").value(6))
                .andExpect(jsonPath("$[0].options[0].label").value("Python"))
                .andExpect(jsonPath("$[3].options[3].label").value("Cursor"));
    }

    @Test
    void requestsWithoutAValidTokenAreRejected() throws Exception {
        mvc.perform(get("/api/polls"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/polls").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/polls").header("Authorization",
                        "Bearer " + token("a@example.com", "another-secret-another-secret-1234567", Duration.ofMinutes(5))))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/polls").header("Authorization",
                        "Bearer " + token("a@example.com", SECRET, Duration.ofMinutes(-5))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resultsStayHiddenUntilTheVoterHasVoted() throws Exception {
        vote("first@example.com", pollId, firstOptionId).andExpect(status().isCreated());

        mvc.perform(get("/api/polls").header("Authorization", bearer("second@example.com")))
                .andExpect(jsonPath("$[0].myOptionId").doesNotExist())
                .andExpect(jsonPath("$[0].totalVotes").value(1))
                .andExpect(jsonPath("$[0].options[0].votes").doesNotExist())
                .andExpect(jsonPath("$[0].options[0].percent").doesNotExist());
    }

    @Test
    void votingReturnsTheResultsAndRemembersTheChoice() throws Exception {
        vote("first@example.com", pollId, firstOptionId).andExpect(status().isCreated());

        vote("second@example.com", pollId, secondOptionId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.myOptionId").value(secondOptionId))
                .andExpect(jsonPath("$.totalVotes").value(2))
                .andExpect(jsonPath("$.options[0].votes").value(1))
                .andExpect(jsonPath("$.options[0].percent").value(50))
                .andExpect(jsonPath("$.options[1].votes").value(1));

        mvc.perform(get("/api/polls").header("Authorization", bearer("second@example.com")))
                .andExpect(jsonPath("$[0].myOptionId").value(secondOptionId))
                .andExpect(jsonPath("$[0].options[0].votes").value(1))
                .andExpect(jsonPath("$[1].myOptionId").doesNotExist());
    }

    @Test
    void anEmailCannotVoteTwiceInAPollEvenForAnotherOption() throws Exception {
        vote("once@example.com", pollId, firstOptionId).andExpect(status().isCreated());

        vote("once@example.com", pollId, secondOptionId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This email has already voted in this poll."));

        assertEquals(1, voteRepo.count());
    }

    @Test
    void anEmailCanVoteOnceInEachPoll() throws Exception {
        vote("both@example.com", pollId, firstOptionId).andExpect(status().isCreated());
        vote("both@example.com", otherPollId, otherPollOptionId).andExpect(status().isCreated());

        assertEquals(2, voteRepo.count());
    }

    @Test
    void anOptionFromAnotherPollOrAMissingPollIsRejected() throws Exception {
        vote("a@example.com", pollId, otherPollOptionId).andExpect(status().isBadRequest());
        vote("a@example.com", 999999L, firstOptionId).andExpect(status().isNotFound());

        mvc.perform(post("/api/polls/" + pollId + "/votes")
                        .header("Authorization", bearer("a@example.com"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Choose an option first."));

        assertEquals(0, voteRepo.count());
    }

    @Test
    void theDatabaseItselfRefusesASecondVote() throws Exception {
        vote("race@example.com", pollId, firstOptionId).andExpect(status().isCreated());

        assertEquals(1, voteRepo.findByVoterEmail("race@example.com").size());
        org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                () -> transactions.executeWithoutResult(status -> {
                    Poll poll = pollRepo.findAllByOrderByIdAsc().get(0);
                    voteRepo.saveAndFlush(new com.tharshi.votingservice.model.Vote(
                            poll, poll.getOptions().get(1), "race@example.com"));
                }));
    }

    private static String adminBearer() throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("auth-service")
                .subject("admin@gmail.com")
                .claim("role", "admin")
                .expirationTime(Date.from(Instant.now().plus(Duration.ofMinutes(5))))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        return "Bearer " + jwt.serialize();
    }

    @Test
    void adminSeesTotalsAndPercentagesForEveryPollWithoutVoting() throws Exception {
        vote("first@example.com", pollId, firstOptionId).andExpect(status().isCreated());
        vote("second@example.com", pollId, firstOptionId).andExpect(status().isCreated());
        vote("third@example.com", pollId, secondOptionId).andExpect(status().isCreated());
        vote("first@example.com", otherPollId, otherPollOptionId).andExpect(status().isCreated());

        String body = mvc.perform(get("/api/admin/stats").header("Authorization", adminBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peopleVoted").value(3))
                .andExpect(jsonPath("$.totalVotes").value(4))
                .andExpect(jsonPath("$.polls.length()").value(4))
                .andExpect(jsonPath("$.polls[0].totalVotes").value(3))
                .andExpect(jsonPath("$.polls[0].options[0].votes").value(2))
                .andExpect(jsonPath("$.polls[0].options[0].percent").value(67))
                .andExpect(jsonPath("$.polls[0].options[1].percent").value(33))
                .andExpect(jsonPath("$.polls[2].totalVotes").value(0))
                .andExpect(jsonPath("$.polls[2].options[0].votes").value(0))
                .andExpect(jsonPath("$.polls[2].options[0].percent").value(0))
                .andReturn().getResponse().getContentAsString();

        // The admin login is public, so voters' emails must never be in this response.
        assertFalse(body.contains("@example.com"));
    }

    @Test
    void adminStatsRefuseEveryoneElse() throws Exception {
        mvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/stats").header("Authorization", bearer("voter@example.com")))
                .andExpect(status().isForbidden());
        // A normal token can't become an admin one just by using the admin's email.
        mvc.perform(get("/api/admin/stats").header("Authorization", bearer("admin@gmail.com")))
                .andExpect(status().isForbidden());
    }

    @Test
    void theAdminAccountCannotVote() throws Exception {
        mvc.perform(post("/api/polls/" + pollId + "/votes")
                        .header("Authorization", adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + firstOptionId + "}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("The admin account can't vote."));

        assertEquals(0, voteRepo.count());
    }

    @Test
    void corsAllowsTheClientAndAddsHeadersToA401() throws Exception {
        mvc.perform(options("/api/polls")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mvc.perform(get("/api/polls").header("Origin", "http://localhost:5173"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
