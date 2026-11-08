package com.tharshi.authservice;

import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.tharshi.authservice.model.User;
import com.tharshi.authservice.repo.UserRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-1234";

    @Autowired
    MockMvc mvc;

    @Autowired
    UserRepo userRepo;

    @BeforeEach
    void clearUsers() {
        userRepo.deleteAll();
    }

    private ResultActions signIn(String email, String password) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        return mvc.perform(post("/api/auth/signin").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void firstSignInCreatesTheAccountAndStoresOnlyAHash() throws Exception {
        signIn("new@example.com", "correct-horse")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newAccount").value(true))
                .andExpect(jsonPath("$.email").value("new@example.com"));

        User user = userRepo.findByEmail("new@example.com").orElseThrow();
        assertNotEquals("correct-horse", user.getPasswordHash());
    }

    @Test
    void tokenIsSignedAndCarriesTheEmail() throws Exception {
        String json = signIn("token@example.com", "correct-horse")
                .andReturn().getResponse().getContentAsString();
        String token = json.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        SignedJWT jwt = SignedJWT.parse(token);
        assertTrue(jwt.verify(new MACVerifier(SECRET.getBytes(StandardCharsets.UTF_8))));
        assertEquals("token@example.com", jwt.getJWTClaimsSet().getSubject());
    }

    @Test
    void sameEmailWithSamePasswordUsesTheSameAccount() throws Exception {
        signIn("back@example.com", "correct-horse").andExpect(status().isOk());

        signIn("back@example.com", "correct-horse")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newAccount").value(false));

        assertEquals(1, userRepo.count());
    }

    @Test
    void sameEmailWithWrongPasswordIsRejected() throws Exception {
        signIn("taken@example.com", "correct-horse").andExpect(status().isOk());

        signIn("taken@example.com", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Wrong password for this email."));
    }

    @Test
    void emailCapitalsAndSpacesDoNotCreateASecondAccount() throws Exception {
        signIn("Mixed@Example.com", "correct-horse").andExpect(status().isOk());

        signIn("mixed@example.COM", "correct-horse")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newAccount").value(false))
                .andExpect(jsonPath("$.email").value("mixed@example.com"));

        assertEquals(1, userRepo.count());
    }

    @Test
    void invalidEmailAndShortPasswordAreRejected() throws Exception {
        signIn("not-an-email", "correct-horse")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("valid email")));

        signIn("short@example.com", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("8 to 72")));

        assertEquals(0, userRepo.count());
    }

    @Test
    void passwordOver72BytesIsRejectedRatherThanCrashing() throws Exception {
        // 40 characters, but 80 bytes in UTF-8.
        signIn("long@example.com", "é".repeat(40))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("That password is too long."));
    }

    private static String tokenFrom(ResultActions signIn) throws Exception {
        return signIn.andReturn().getResponse().getContentAsString()
                .replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void adminSignsInWithoutCreatingAUserRow() throws Exception {
        String token = tokenFrom(signIn("Admin@Gmail.com", "pass-admin123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin").value(true))
                .andExpect(jsonPath("$.email").value("admin@gmail.com")));

        assertEquals("admin", SignedJWT.parse(token).getJWTClaimsSet().getClaim("role"));
        assertEquals(0, userRepo.count());
    }

    @Test
    void wrongAdminPasswordIsRejectedAndCannotClaimTheEmail() throws Exception {
        signIn("admin@gmail.com", "someone-elses-password")
                .andExpect(status().isUnauthorized());

        assertEquals(0, userRepo.count());
    }

    @Test
    void normalUsersGetNoAdminRole() throws Exception {
        String token = tokenFrom(signIn("voter@example.com", "correct-horse")
                .andExpect(jsonPath("$.admin").value(false)));

        assertEquals(null, SignedJWT.parse(token).getJWTClaimsSet().getClaim("role"));
    }

    @Test
    void adminStatsCountRegisteredUsers() throws Exception {
        signIn("one@example.com", "correct-horse");
        signIn("two@example.com", "correct-horse");
        String token = tokenFrom(signIn("admin@gmail.com", "pass-admin123"));

        mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredUsers").value(2));
    }

    @Test
    void anOldUserRowForTheAdminEmailIsNotCountedAndGivesNoAccess() throws Exception {
        userRepo.saveAndFlush(new User("admin@gmail.com", "old-hash"));
        String token = tokenFrom(signIn("admin@gmail.com", "pass-admin123"));

        mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.registeredUsers").value(0));
        signIn("admin@gmail.com", "old-hash").andExpect(status().isUnauthorized());
    }

    @Test
    void adminStatsRefuseEveryoneElse() throws Exception {
        String voterToken = tokenFrom(signIn("voter@example.com", "correct-horse"));

        mvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + voterToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void theClientCanCallAdminStatsAcrossOrigins() throws Exception {
        mvc.perform(options("/api/admin/stats")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void onlyTheClientOriginPassesCors() throws Exception {
        mvc.perform(options("/api/auth/signin")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mvc.perform(options("/api/auth/signin")
                        .header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
