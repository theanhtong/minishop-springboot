package com.tongtheanh.minishop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.support.IntegrationTest;
import org.junit.jupiter.api.Test;

class MinishopApplicationTests extends IntegrationTest {

    @Test
    void connectsToPostgresAndRedis() {
        assertThat(jdbc.queryForObject("select 1", Integer.class)).isEqualTo(1);

        redis.opsForValue().set("test:ping", "pong");
        assertThat(redis.opsForValue().get("test:ping")).isEqualTo("pong");
    }

    @Test
    void swaggerUiIsAvailable() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
