package com.tongtheanh.minishop.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tongtheanh.minishop.auth.dto.RegisterRequest;
import com.tongtheanh.minishop.support.IntegrationTest;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

class AuthTests extends IntegrationTest {

    private static final String PASSWORD = "secret123";

    @Autowired
    private AuthService authService;
    @Autowired
    private JwtEncoder jwtEncoder;

    @Test
    void registerCreatesACustomer() throws Exception {
        register("Reg@Example.com", PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("reg@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.hashedPassword").doesNotExist());

        assertThat(jdbc.queryForObject(
                "select hashed_password from users where email = 'reg@example.com'", String.class))
                .startsWith("$2").doesNotContain(PASSWORD);
    }

    @Test
    void ignoresARoleSentByTheClient() throws Exception {
        postJson("/auth/register", """
                {"email": "sneaky@example.com", "password": "secret123", "fullName": "Sneaky", "role": "ADMIN"}""");

        assertThat(jdbc.queryForObject("select role from users where email = 'sneaky@example.com'", String.class))
                .isEqualTo("CUSTOMER");
    }

    @ParameterizedTest
    @CsvSource({"not-an-email, secret123, email", "short@example.com, short, password"})
    void namesTheInvalidField(String email, String password, String field) throws Exception {
        register(email, password)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors." + field).exists());
    }

    // bcrypt counts bytes, not characters: each "ế" takes 3 bytes in UTF-8.
    @Test
    void limitsPasswordTo72Bytes() throws Exception {
        register("pw72@example.com", "ế".repeat(24)).andExpect(status().isCreated());
        register("pw75@example.com", "ế".repeat(25)).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() throws Exception {
        register("dup@example.com", PASSWORD).andExpect(status().isCreated());
        register("DUP@example.com", PASSWORD).andExpect(status().isConflict());
    }

    @Test
    void registeringTheSameEmailAtOnceCreatesOneUser() throws Exception {
        Callable<?> register = () -> authService.register(
                new RegisterRequest("race@example.com", PASSWORD, "Race"));

        List<Throwable> errors = runTogether(Collections.nCopies(10, register));

        assertThat(errors).hasSize(9).allSatisfy(error ->
                assertThat(error).isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT)));
    }

    @Test
    void loginReturnsAWorkingToken() throws Exception {
        register("login@example.com", PASSWORD).andExpect(status().isCreated());

        String body = login("Login@example.com", PASSWORD)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.accessToken");

        me(token).andExpect(status().isOk()).andExpect(jsonPath("$.email").value("login@example.com"));
        me("x" + token).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        register("wrong@example.com", PASSWORD).andExpect(status().isCreated());

        login("wrong@example.com", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        login("nobody@example.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test
    void rejectsMissingAndExpiredTokens() throws Exception {
        mvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Missing, invalid or expired token"));

        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject("1")
                .issuedAt(now.minusSeconds(1000)).expiresAt(now.minusSeconds(100)).build();
        String expired = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        me(expired).andExpect(status().isUnauthorized());
    }

    private ResultActions register(String email, String password) throws Exception {
        return postJson("/auth/register", """
                {"email": "%s", "password": "%s", "fullName": "Test User"}""".formatted(email, password));
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    private ResultActions me(String token) throws Exception {
        return mvc.perform(get("/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
