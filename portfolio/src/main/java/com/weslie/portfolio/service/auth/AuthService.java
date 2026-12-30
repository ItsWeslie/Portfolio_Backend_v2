package com.weslie.portfolio.service.auth;

import com.github.benmanes.caffeine.cache.LoadingCache;
import com.weslie.portfolio.dto.auth.AdminResponse;
import com.weslie.portfolio.dto.auth.LoginRequest;
import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final SecurityContextRepository contexts;
    private final LoadingCache<String, Bucket> loginBuckets;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

    public AdminResponse login(LoginRequest credentials,
                               HttpServletRequest request,
                               HttpServletResponse response) {

        if (!Objects.requireNonNull(loginBuckets.get(request.getRemoteAddr())).tryConsume(1)) {
            log.warn("Admin login rejected reason=rate_limited");
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }

        if (credentials.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }

        Authentication authentication;

        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken
                            .unauthenticated(
                                    credentials.email(),
                                    credentials.password()));

        } catch (BadCredentialsException | AccountStatusException | UsernameNotFoundException ex) {
            // Keep the event useful without recording submitted usernames or credentials.
            log.warn("Admin login rejected reason=invalid_credentials");
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }

        sessionStrategy.onAuthentication(authentication, request, response);

        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        log.info("Admin login succeeded");

        return me(authentication);
    }

    public AdminResponse me(Authentication authentication) {
        return new AdminResponse(authentication.getName(), "ADMIN");
    }

    public void logout(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        logoutHandler.logout(request, response, authentication);
        log.info("Admin logout completed");
    }
}
