package com.tongtheanh.minishop.user;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;

    private String hashedPassword;

    private String fullName;

    @Enumerated(EnumType.STRING)
    private Role role = Role.CUSTOMER;

    private Instant createdAt = Instant.now();

    public User(String email, String hashedPassword, String fullName) {
        this.email = email;
        this.hashedPassword = hashedPassword;
        this.fullName = fullName;
    }

    public static User admin(String email, String hashedPassword, String fullName) {
        User user = new User(email, hashedPassword, fullName);
        user.role = Role.ADMIN;
        return user;
    }
}
