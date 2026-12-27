package com.tongtheanh.minishop.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tongtheanh.minishop.product.dto.ProductRequest;
import com.tongtheanh.minishop.support.IntegrationTest;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

class ProductTests extends IntegrationTest {

    @Autowired
    private ProductService productService;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private TransactionTemplate transaction;

    @Test
    void adminAddsAProductAndEveryoneSeesIt() throws Exception {
        mvc.perform(json(post("/admin/products"), "{\"name\": \"Shirt\", \"price\": 200000}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stock").value(0));

        mvc.perform(get("/products?size=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Shirt"))
                .andExpect(jsonPath("$.items[0].price").value(200000));
    }

    @Test
    void customersCannotManageProducts() throws Exception {
        Long id = newProduct(100, 10);
        String customer = bearer(newCustomer());
        String body = "{\"name\": \"Hacked\", \"price\": 1}";

        mvc.perform(json(post("/admin/products"), body).header(HttpHeaders.AUTHORIZATION, customer))
                .andExpect(status().isForbidden());
        mvc.perform(json(put("/admin/products/" + id), body).header(HttpHeaders.AUTHORIZATION, customer))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/admin/products/" + id + "/stock"), "{\"quantity\": 5}")
                        .header(HttpHeaders.AUTHORIZATION, customer))
                .andExpect(status().isForbidden());
        mvc.perform(json(put("/admin/products/" + id), body)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\": \"\", \"price\": 1000}",
            "{\"name\": \"Free\", \"price\": 0}",
            "{\"name\": \"Negative\", \"price\": -1}"
    })
    void rejectsInvalidProducts(String body) throws Exception {
        mvc.perform(json(post("/admin/products"), body).header(HttpHeaders.AUTHORIZATION, bearer(admin())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1));
    }

    @Test
    void unknownProductIsNotFound() throws Exception {
        mvc.perform(get("/products/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Product not found"));
        mvc.perform(json(post("/admin/products/999999/stock"), "{\"quantity\": 5}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin())))
                .andExpect(status().isNotFound());
    }

    @Test
    void secondReadComesFromTheCache() {
        Long id = newProduct(100, 10);
        productService.getProduct(id);

        jdbc.update("update products set price = 999 where id = ?", id);

        assertThat(productService.getProduct(id).price()).isEqualTo(100);
        assertThat(redis.getExpire("product:" + id, TimeUnit.SECONDS)).isBetween(1L, 300L);
    }

    @Test
    void changesAreVisibleRightAway() throws Exception {
        Long id = newProduct(100, 10);
        productService.getProduct(id);

        mvc.perform(json(put("/admin/products/" + id), "{\"name\": \"New name\", \"price\": 120}")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin()))).andExpect(status().isOk());
        mvc.perform(get("/products/" + id))
                .andExpect(jsonPath("$.name").value("New name"))
                .andExpect(jsonPath("$.price").value(120));

        mvc.perform(json(post("/admin/products/" + id + "/stock"), "{\"quantity\": 5}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(15));
        mvc.perform(get("/products/" + id)).andExpect(jsonPath("$.stock").value(15));
    }

    @Test
    void cacheIsClearedOnlyAfterTheCommit() {
        Long id = newProduct(100, 10);
        productService.getProduct(id);

        transaction.executeWithoutResult(status -> {
            productService.update(id, new ProductRequest("Shirt", 120));
            assertThat(redis.hasKey("product:" + id)).isTrue();
        });

        assertThat(redis.hasKey("product:" + id)).isFalse();
    }

    @Test
    void failedChangeKeepsTheOldPrice() {
        Long id = newProduct(100, 10);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            productService.update(id, new ProductRequest("Shirt", 120));
            productRepository.flush();
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(productService.getProduct(id).price()).isEqualTo(100);
    }

    @Test
    void changingThePriceDoesNotOverwriteStock() {
        Long id = newProduct(100, 10);

        transaction.executeWithoutResult(status -> {
            Product product = productRepository.findById(id).orElseThrow();
            // Someone buys 3 while the admin still has the old product in memory.
            CompletableFuture.runAsync(() ->
                    jdbc.update("update products set stock = stock - 3 where id = ?", id)).join();
            product.update("Shirt", 120);
        });

        assertThat(jdbc.queryForMap("select price, stock from products where id = ?", id))
                .containsEntry("price", 120L).containsEntry("stock", 7);
    }

    @Test
    void adminsCanRemoveStockButNotBelowZero() throws Exception {
        Long id = newProduct(100, 10);
        productService.getProduct(id); // fills the cache

        adjustStock(id, -3).andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(7));
        adjustStock(id, -8).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Not enough stock: only 7 left"));
        adjustStock(id, 0).andExpect(status().isBadRequest());

        mvc.perform(get("/products/" + id)).andExpect(jsonPath("$.stock").value(7));
        adjustStock(id, -7).andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(0));
    }

    @Test
    void removingStockAtOnceNeverGoesBelowZero() throws Exception {
        Long id = newProduct(100, 10);

        // Only 3 of the 20 fit.
        assertThat(runTogether(Collections.nCopies(20, () -> productService.adjustStock(id, -3)))).hasSize(17);

        assertThat(jdbc.queryForObject("select stock from products where id = ?", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void addingStockAtOnceLosesNothing() throws Exception {
        Long id = newProduct(100, 0);

        assertThat(runTogether(Collections.nCopies(20, () -> productService.adjustStock(id, 5)))).isEmpty();

        assertThat(jdbc.queryForObject("select stock from products where id = ?", Integer.class, id)).isEqualTo(100);
    }

    private ResultActions adjustStock(Long id, int quantity) throws Exception {
        return mvc.perform(json(post("/admin/products/" + id + "/stock"), "{\"quantity\": " + quantity + "}")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin())));
    }

    private Long newProduct(long price, int stock) {
        return productRepository.save(new Product("Shirt", price, stock)).getId();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
