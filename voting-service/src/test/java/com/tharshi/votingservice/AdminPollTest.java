package com.tharshi.votingservice;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.tharshi.votingservice.config.PollSeeder;
import com.tharshi.votingservice.model.Poll;
import com.tharshi.votingservice.model.PollOption;
import com.tharshi.votingservice.repo.PollRepo;
import com.tharshi.votingservice.repo.VoteRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** These tests add and delete polls, so the next test class gets a fresh database. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AdminPollTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-1234";
    private static final String SUPER_PASSWORD = "test-super-password";

    @Autowired
    MockMvc mvc;

    @Autowired
    PollRepo pollRepo;

    @Autowired
    VoteRepo voteRepo;

    @Autowired
    PollSeeder pollSeeder;

    @Autowired
    TransactionTemplate transactions;

    @BeforeEach
    void clearVotes() {
        voteRepo.deleteAll();
    }

    private static String bearer(String email, boolean admin) throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer("auth-service")
                .subject(email)
                .expirationTime(Date.from(Instant.now().plus(Duration.ofMinutes(5))));
        if (admin) {
            claims.claim("role", "admin");
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
        jwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        return "Bearer " + jwt.serialize();
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request, String superPassword) throws Exception {
        request.header("Authorization", bearer("admin@gmail.com", true));
        if (superPassword != null) {
            request.header("X-Super-Password", superPassword);
        }
        return mvc.perform(request);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static final String NEW_POLL = """
            {"question":"Tabs or spaces?","note":"  ","options":[{"label":"Tabs"},{"label":" Spaces "}]}""";

    private Long createPoll() throws Exception {
        String body = asAdmin(json(post("/api/admin/polls"), NEW_POLL), SUPER_PASSWORD)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.valueOf(body.replaceAll("\\D", ""));
    }

    private Poll loadPoll(Long id) {
        return transactions.execute(status -> {
            Poll poll = pollRepo.findAllByOrderByIdAsc().stream()
                    .filter(item -> item.getId().equals(id)).findFirst().orElse(null);
            if (poll != null) {
                poll.getOptions().size();
            }
            return poll;
        });
    }

    private void vote(String email, Long pollId, Long optionId) throws Exception {
        mvc.perform(json(post("/api/polls/" + pollId + "/votes"), "{\"optionId\":" + optionId + "}")
                        .header("Authorization", bearer(email, false)))
                .andExpect(status().isCreated());
    }

    @Test
    void adminCreatesAQuestionAndInputIsTidied() throws Exception {
        Poll poll = loadPoll(createPoll());

        assertEquals("Tabs or spaces?", poll.getQuestion());
        assertEquals("", poll.getNote());
        assertEquals(List.of("Tabs", "Spaces"), poll.getOptions().stream().map(PollOption::getLabel).toList());
    }

    @Test
    void everyChangeNeedsTheCorrectSuperPassword() throws Exception {
        Long pollId = createPoll();
        long pollsBefore = pollRepo.count();

        asAdmin(json(post("/api/admin/polls"), NEW_POLL), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Wrong super password."));
        asAdmin(json(put("/api/admin/polls/" + pollId), NEW_POLL), "wrong")
                .andExpect(status().isForbidden());
        asAdmin(delete("/api/admin/polls/" + pollId), "wrong")
                .andExpect(status().isForbidden());
        asAdmin(post("/api/admin/super-password/check"), "wrong")
                .andExpect(status().isForbidden());
        asAdmin(post("/api/admin/super-password/check"), SUPER_PASSWORD)
                .andExpect(status().isNoContent());

        assertEquals(pollsBefore, pollRepo.count());
    }

    @Test
    void theSuperPasswordAloneIsNotEnoughWithoutTheAdminLogin() throws Exception {
        mvc.perform(json(post("/api/admin/polls"), NEW_POLL)
                        .header("Authorization", bearer("voter@example.com", false))
                        .header("X-Super-Password", SUPER_PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only the admin can see this."));
        mvc.perform(json(post("/api/admin/polls"), NEW_POLL).header("X-Super-Password", SUPER_PASSWORD))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void fiveWrongTriesLockEveryoneOutEvenWithTheRightPassword() throws Exception {
        for (int i = 0; i < 5; i++) {
            asAdmin(post("/api/admin/super-password/check"), "guess-" + i).andExpect(status().isForbidden());
        }
        asAdmin(post("/api/admin/super-password/check"), SUPER_PASSWORD)
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void invalidQuestionsAreRejected() throws Exception {
        asAdmin(json(post("/api/admin/polls"),
                        "{\"question\":\"\",\"options\":[{\"label\":\"A\"},{\"label\":\"B\"}]}"), SUPER_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Enter the question."));
        asAdmin(json(post("/api/admin/polls"),
                        "{\"question\":\"Q?\",\"options\":[{\"label\":\"Only one\"}]}"), SUPER_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A question needs 2 to 10 options."));
        asAdmin(json(post("/api/admin/polls"),
                        "{\"question\":\"Q?\",\"options\":[{\"label\":\"Same\"},{\"label\":\"same \"}]}"), SUPER_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Each option must be different."));
    }

    @Test
    void editingRenamesAddsReordersAndRemovesUnvotedOptions() throws Exception {
        Long pollId = createPoll();
        Poll poll = loadPoll(pollId);
        Long tabs = poll.getOptions().get(0).getId();
        vote("a@example.com", pollId, tabs);

        String body = "{\"question\":\"Tabs, spaces or both?\",\"note\":\"Be honest.\",\"options\":["
                + "{\"label\":\"Both\"},{\"id\":" + tabs + ",\"label\":\"Tab key\"}]}";
        asAdmin(json(put("/api/admin/polls/" + pollId), body), SUPER_PASSWORD)
                .andExpect(status().isNoContent());

        Poll edited = loadPoll(pollId);
        assertEquals("Tabs, spaces or both?", edited.getQuestion());
        assertEquals("Be honest.", edited.getNote());
        assertEquals(List.of("Both", "Tab key"), edited.getOptions().stream().map(PollOption::getLabel).toList());
        // The vote follows the renamed option.
        assertEquals(1, voteRepo.countByOptionId(tabs));
    }

    @Test
    void anOptionWithVotesCannotBeRemoved() throws Exception {
        Long pollId = createPoll();
        Poll poll = loadPoll(pollId);
        Long tabs = poll.getOptions().get(0).getId();
        Long spaces = poll.getOptions().get(1).getId();
        vote("a@example.com", pollId, tabs);

        String body = "{\"question\":\"Q?\",\"options\":[{\"id\":" + spaces + ",\"label\":\"Spaces\"},{\"label\":\"New\"}]}";
        asAdmin(json(put("/api/admin/polls/" + pollId), body), SUPER_PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "\"Tabs\" has votes, so it can't be removed. Delete the whole question to remove its votes."));

        assertEquals("Tabs or spaces?", loadPoll(pollId).getQuestion());
    }

    @Test
    void anOptionFromAnotherQuestionCannotBeUsed() throws Exception {
        Long pollId = createPoll();
        Long otherOption = loadPoll(createPoll()).getOptions().get(0).getId();

        String body = "{\"question\":\"Q?\",\"options\":[{\"id\":" + otherOption + ",\"label\":\"X\"},{\"label\":\"Y\"}]}";
        asAdmin(json(put("/api/admin/polls/" + pollId), body), SUPER_PASSWORD)
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletingAQuestionRemovesItsVotesOnly() throws Exception {
        Long pollId = createPoll();
        Long keptPollId = createPoll();
        vote("a@example.com", pollId, loadPoll(pollId).getOptions().get(0).getId());
        vote("a@example.com", keptPollId, loadPoll(keptPollId).getOptions().get(0).getId());

        asAdmin(delete("/api/admin/polls/" + pollId), SUPER_PASSWORD).andExpect(status().isNoContent());

        assertEquals(null, loadPoll(pollId));
        assertEquals(1, voteRepo.count());
        asAdmin(delete("/api/admin/polls/" + pollId), SUPER_PASSWORD).andExpect(status().isNotFound());
    }

    @Test
    void deletingEveryQuestionDoesNotBringTheSamplesBack() throws Exception {
        for (Poll poll : pollRepo.findAllByOrderByIdAsc()) {
            asAdmin(delete("/api/admin/polls/" + poll.getId()), SUPER_PASSWORD).andExpect(status().isNoContent());
        }
        assertEquals(0, pollRepo.count());

        pollSeeder.run();

        assertTrue(pollRepo.count() == 0, "The samples were added again");
    }

    @Test
    void theClientCanSendTheSuperPasswordAcrossOrigins() throws Exception {
        mvc.perform(options("/api/admin/polls/1")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type, X-Super-Password"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
