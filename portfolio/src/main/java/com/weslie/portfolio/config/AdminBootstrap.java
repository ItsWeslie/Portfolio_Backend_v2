package com.weslie.portfolio.config;

import com.weslie.portfolio.dto.auth.LoginRequest;
import com.weslie.portfolio.model.Admin;
import com.weslie.portfolio.repository.AdminRepo;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final Environment environment;
    private final AdminRepo admins;
    private final JdbcTemplate jdbc;
    private final Validator validator;
    private final PasswordEncoder encoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = environment.getProperty("studio.bootstrap.email", "");
        String password = environment.getProperty("studio.bootstrap.password", "");
        if (email.isEmpty() && password.isEmpty()) {
            return;
        }

        // Serialize first startup across instances without blocking ordinary reads.
        jdbc.execute("LOCK TABLE admins IN SHARE ROW EXCLUSIVE MODE");
        if (admins.count() > 0) {
            return;
        }

        LoginRequest credentials = new LoginRequest(email, password);
        if (!validator.validate(credentials).isEmpty() || password.length() < 15
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Provide a valid bootstrap email and a password of at least "
                    + "15 characters and at most 72 UTF-8 bytes");
        }

        admins.save(Admin.builder()
                .email(credentials.email())
                .passwordHash(encoder.encode(password))
                .enabled(true)
                .build());
    }
}
