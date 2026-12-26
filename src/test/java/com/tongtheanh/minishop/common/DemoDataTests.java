package com.tongtheanh.minishop.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("demo")
class DemoDataTests extends IntegrationTest {

    @Autowired
    private DemoData demoData;

    @ParameterizedTest
    @CsvSource({"alice, CUSTOMER", "bob, CUSTOMER", "manager, ADMIN"})
    void demoUsersCanLogIn(String name, String role) throws Exception {
        mvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s@example.com", "password": "%s"}""".formatted(name, DemoData.PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value(role));
    }

    @Test
    void startingAgainAddsNothing() {
        demoData.run(null);

        assertThat(jdbc.queryForObject("select count(*) from products", Long.class)).isEqualTo(12);
    }
}
