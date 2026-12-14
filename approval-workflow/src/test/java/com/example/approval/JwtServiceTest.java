package com.example.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.approval.model.User;
import com.example.approval.model.enums.Role;
import com.example.approval.security.JwtService;
import com.example.approval.security.UserPrincipal;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    @Test
    void generatesAndValidatesJwtWithUserSubject() {
        String base64Secret = Base64.getEncoder().encodeToString(
                "012345678901234567890123456789012345678901234567".getBytes());
        JwtService jwtService = new JwtService(base64Secret, 3600000);

        User user = new User();
        user.setId("6744b0a1f1a2b3c4d5e6f004");
        user.setEmail("asha@approvalflow.test");
        user.setRole(Role.USER);
        user.setActive(true);

        String token = jwtService.generateToken(new UserPrincipal(user));
        assertThat(jwtService.isValid(token)).isTrue();
        assertThat(jwtService.extractUserId(token)).isEqualTo("6744b0a1f1a2b3c4d5e6f004");
        assertThat(jwtService.isValid(token + "tampered")).isFalse();
    }

    @Test
    void generatesEphemeralKeyWhenSecretBlankAndRejectsShortSecret() {
        JwtService ephemeral = new JwtService("", 3600000);
        User user = new User();
        user.setId("6744b0a1f1a2b3c4d5e6f001");
        user.setEmail("admin@approvalflow.test");
        user.setRole(Role.ADMIN);
        user.setActive(true);

        String token = ephemeral.generateToken(new UserPrincipal(user));
        assertThat(ephemeral.isValid(token)).isTrue();

        String shortSecret = Base64.getEncoder().encodeToString("too-short".getBytes());
        assertThatThrownBy(() -> new JwtService(shortSecret, 3600000))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
