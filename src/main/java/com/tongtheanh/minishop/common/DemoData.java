package com.tongtheanh.minishop.common;

import com.tongtheanh.minishop.product.Product;
import com.tongtheanh.minishop.product.ProductRepository;
import com.tongtheanh.minishop.user.User;
import com.tongtheanh.minishop.user.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// The password is public, so never use the "demo" profile in production.
@Component
@Profile("demo")
@RequiredArgsConstructor
@Slf4j
public class DemoData implements ApplicationRunner {

    public static final String PASSWORD = "password123";

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByEmail("alice@example.com")) {
            log.info("Demo data already exists");
            return;
        }

        String hash = passwordEncoder.encode(PASSWORD);
        userRepository.saveAll(List.of(
                new User("alice@example.com", hash, "Alice Nguyen"),
                new User("bob@example.com", hash, "Bob Tran"),
                User.admin("manager@example.com", hash, "Demo Manager")));

        productRepository.saveAll(List.of(
                new Product("Chuột không dây", 250_000, 100),
                new Product("Bàn phím cơ", 890_000, 50),
                new Product("Tai nghe Bluetooth", 650_000, 30),
                new Product("Loa Bluetooth", 480_000, 40),
                new Product("Cáp sạc USB-C", 120_000, 60),
                new Product("Màn hình 27 inch", 4_500_000, 20),
                new Product("Củ sạc nhanh 65W", 390_000, 80),
                new Product("Thẻ nhớ 128GB", 280_000, 70),
                new Product("Ổ cứng SSD 1TB", 1_790_000, 25),
                new Product("Pin dự phòng giảm giá", 199_000, 10),
                new Product("Laptop bản giới hạn", 25_000_000, 1),
                new Product("Webcam Full HD", 550_000, 0)));
        log.info("Demo data created");
    }
}
