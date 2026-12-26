package com.tongtheanh.minishop.product;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @Modifying
    @Query(value = "UPDATE products SET stock = stock + :quantity WHERE id = :id", nativeQuery = true)
    int addStock(@Param("id") Long id, @Param("quantity") int quantity);
}
