package com.tongtheanh.minishop.cart;

import com.tongtheanh.minishop.cart.dto.CartItemRequest;
import com.tongtheanh.minishop.cart.dto.CartResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @GetMapping
    public CartResponse getCart(@AuthenticationPrincipal Jwt jwt) {
        return cartService.getCart(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping("/items/{productId}")
    public CartResponse setItem(@AuthenticationPrincipal Jwt jwt, @PathVariable Long productId,
                                @Valid @RequestBody CartItemRequest request) {
        Long userId = Long.valueOf(jwt.getSubject());
        cartService.setItem(userId, productId, request.quantity());
        return cartService.getCart(userId);
    }

    @DeleteMapping("/items/{productId}")
    public CartResponse removeItem(@AuthenticationPrincipal Jwt jwt, @PathVariable Long productId) {
        Long userId = Long.valueOf(jwt.getSubject());
        cartService.removeItem(userId, productId);
        return cartService.getCart(userId);
    }
}
