package com.tongtheanh.minishop.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.auth.dto.LoginRequest;
import com.tongtheanh.minishop.auth.dto.RegisterRequest;
import com.tongtheanh.minishop.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

class RoleTests extends IntegrationTest {

    // No such page exists, so an admin who passes the role check gets 404.
    private static final String ADMIN_PATH = "/admin/nothing-here";

    @Autowired
    private AuthService authService;
    @Autowired
    private AdminSetup adminSetup;

    @Test
    void onlyAdminsPassTheRoleCheck() throws Exception {
        authService.register(new RegisterRequest("customer@example.com", "secret123", "Customer"));

        mvc.perform(get(ADMIN_PATH)).andExpect(status().isUnauthorized());
        open("customer@example.com", "secret123")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("You are not allowed to do this"));
        open("admin@example.com", "admin-secret").andExpect(status().isNotFound());
    }

    @Test
    void adminsCannotBuy() throws Exception {
        for (String path : new String[] {"/cart", "/orders"}) {
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(admin()))).andExpect(status().isForbidden());
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(newCustomer()))).andExpect(status().isOk());
        }
    }

    @Test
    void restartDoesNotCreateASecondAdmin() {
        adminSetup.run(null);

        assertThat(jdbc.queryForObject("select count(*) from users where role = 'ADMIN'", Long.class)).isEqualTo(1);
    }

    private ResultActions open(String email, String password) throws Exception {
        String token = authService.login(new LoginRequest(email, password)).accessToken();
        return mvc.perform(get(ADMIN_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
