package com.tongtheanh.minishop.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import com.tongtheanh.minishop.support.IntegrationTest;
import com.tongtheanh.minishop.user.User;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class CartTests extends IntegrationTest {

    @Autowired
    private CartService cartService;
    @Autowired
    private ProductRepository productRepository;

    private User customer;

    @BeforeEach
    void createCustomer() {
        customer = newCustomer();
    }

    @Test
    void newCartIsEmpty() throws Exception {
        cart().andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalAmount").value(0));
    }

    @Test
    void addsChangesAndRemovesItems() throws Exception {
        Long shirt = newProduct(200_000, 10);
        Long hat = newProduct(50_000, 10);

        setItem(shirt, 1).andExpect(status().isOk());
        setItem(hat, 1).andExpect(jsonPath("$.totalAmount").value(250_000));
        setItem(shirt, 3)
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.items[0].subtotal").value(600_000))
                .andExpect(jsonPath("$.totalAmount").value(650_000));

        mvc.perform(delete("/cart/items/" + shirt).header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalAmount").value(50_000));
    }

    @Test
    void showsTheCurrentPrice() throws Exception {
        Long shirt = newProduct(200_000, 10);
        setItem(shirt, 2);

        jdbc.update("update products set price = 180000 where id = ?", shirt);

        cart().andExpect(jsonPath("$.totalAmount").value(360_000));
    }

    @Test
    void doesNotReserveStock() throws Exception {
        Long shirt = newProduct(200_000, 1);

        setItem(shirt, 5)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].stock").value(1));

        assertThat(jdbc.queryForObject("select stock from products where id = ?", Integer.class, shirt)).isEqualTo(1);
    }

    @Test
    void customersDoNotSeeEachOthersCarts() throws Exception {
        setItem(newProduct(200_000, 10), 1);

        mvc.perform(get("/cart").header(HttpHeaders.AUTHORIZATION, bearer(newCustomer())))
                .andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/cart")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 101})
    void rejectsInvalidQuantities(int quantity) throws Exception {
        setItem(newProduct(200_000, 10), quantity)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.quantity").exists());
    }

    @Test
    void rejectsUnknownProducts() throws Exception {
        setItem(999_999L, 1).andExpect(status().isNotFound());
        cart().andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void everyChangeKeepsTheCartForThirtyMoreDays() throws Exception {
        String key = "cart:" + customer.getId();
        setItem(newProduct(200_000, 10), 1);
        redis.expire(key, 1, TimeUnit.HOURS);

        setItem(newProduct(50_000, 10), 1);

        assertThat(redis.getExpire(key, TimeUnit.DAYS)).isBetween(29L, 30L);
    }

    @Test
    void changesFromManyTabsAreAllKept() throws Exception {
        List<Callable<?>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Long product = newProduct(1000, 10);
            tasks.add(() -> {
                cartService.setItem(customer.getId(), product, 1);
                return null;
            });
        }

        assertThat(runTogether(tasks)).isEmpty();

        assertThat(cartService.getQuantities(customer.getId())).hasSize(20);
    }

    private Long newProduct(long price, int stock) {
        return productRepository.save(new Product("Product", price, stock)).getId();
    }

    private ResultActions cart() throws Exception {
        return mvc.perform(get("/cart").header(HttpHeaders.AUTHORIZATION, bearer(customer)));
    }

    private ResultActions setItem(Long productId, int quantity) throws Exception {
        return mvc.perform(put("/cart/items/" + productId)
                .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantity\": %d}".formatted(quantity)));
    }
}
