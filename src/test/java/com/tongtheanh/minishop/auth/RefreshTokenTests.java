package com.tongtheanh.minishop.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tongtheanh.minishop.auth.dto.LoginRequest;
import com.tongtheanh.minishop.auth.dto.LoginResponse;
import com.tongtheanh.minishop.auth.dto.RegisterRequest;
import com.tongtheanh.minishop.common.SecretToken;
import com.tongtheanh.minishop.support.IntegrationTest;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class RefreshTokenTests extends IntegrationTest {

    @Autowired
    private AuthService authService;

    @Test
    void refreshReturnsAWorkingAccessToken() throws Exception {
        LoginResponse login = newLogin("refresh@example.com");

        String body = send("/auth/refresh", login.refreshToken())
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get("/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(body, "$.accessToken")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("refresh@example.com"));
    }

    @Test
    void redisKeepsOnlyTheHashForSevenDays() {
        LoginResponse login = newLogin("hash@example.com");

        assertThat(redis.hasKey("refresh_token:" + login.refreshToken())).isFalse();
        String key = "refresh_token:" + SecretToken.hash(login.refreshToken());
        assertThat(redis.opsForValue().get(key)).isEqualTo(login.user().id().toString());
        assertThat(redis.getExpire(key, TimeUnit.HOURS)).isBetween(24L * 7 - 1, 24L * 7);
    }

    @Test
    void logoutEndsOnlyThisSession() throws Exception {
        LoginResponse phone = newLogin("devices@example.com");
        LoginResponse laptop = authService.login(new LoginRequest("devices@example.com", "secret123"));

        send("/auth/logout", phone.refreshToken()).andExpect(status().isNoContent());

        send("/auth/refresh", phone.refreshToken()).andExpect(status().isUnauthorized());
        send("/auth/refresh", laptop.refreshToken()).andExpect(status().isOk());
        send("/auth/logout", phone.refreshToken()).andExpect(status().isNoContent());
    }

    @Test
    void rejectsUnknownAndEmptyTokens() throws Exception {
        send("/auth/refresh", "unknown")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid or expired refresh token"));
        send("/auth/refresh", "").andExpect(status().isBadRequest());
    }

    private LoginResponse newLogin(String email) {
        authService.register(new RegisterRequest(email, "secret123", "Test User"));
        return authService.login(new LoginRequest(email, "secret123"));
    }

    private ResultActions send(String path, String refreshToken) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\": \"%s\"}".formatted(refreshToken)));
    }
}
