package com.tongtheanh.minishop.order;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Embeddable
public record Recipient(
        @Column(name = "recipient_name") @NotBlank @Size(max = 100) String name,
        @Column(name = "recipient_phone") @NotNull
        @Pattern(regexp = "0\\d{9}", message = "must be 10 digits and start with 0") String phone,
        @Column(name = "recipient_address") @NotBlank @Size(max = 300) String address) {
}
