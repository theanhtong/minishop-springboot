package com.tongtheanh.minishop.auth.dto;

import com.tongtheanh.minishop.user.UserResponse;

public record LoginResponse(String accessToken, String refreshToken, UserResponse user) {
}
