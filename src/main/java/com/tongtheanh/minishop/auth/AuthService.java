package com.tongtheanh.minishop.auth;

import com.tongtheanh.minishop.auth.dto.AccessTokenResponse;
import com.tongtheanh.minishop.auth.dto.LoginRequest;
import com.tongtheanh.minishop.auth.dto.LoginResponse;
import com.tongtheanh.minishop.auth.dto.RegisterRequest;
import com.tongtheanh.minishop.user.User;
import com.tongtheanh.minishop.user.UserRepository;
import com.tongtheanh.minishop.user.UserResponse;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final RefreshTokenService refreshTokenService;

    public UserResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        User user = new User(email, passwordEncoder.encode(request.password()), request.fullName());
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Another request registered the same email after the check above.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists", e);
        }
        return UserResponse.from(user);
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalize(request.email()))
                .filter(u -> passwordEncoder.matches(request.password(), u.getHashedPassword()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        return new LoginResponse(
                tokenService.createAccessToken(user),
                refreshTokenService.create(user.getId()),
                UserResponse.from(user));
    }

    public AccessTokenResponse refresh(String refreshToken) {
        User user = refreshTokenService.findUserId(refreshToken)
                .flatMap(userRepository::findById)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token"));
        return new AccessTokenResponse(tokenService.createAccessToken(user));
    }

    public void logout(String refreshToken) {
        refreshTokenService.delete(refreshToken);
    }

    private static String normalize(String email) {
        return email.toLowerCase(Locale.ROOT);
    }
}
