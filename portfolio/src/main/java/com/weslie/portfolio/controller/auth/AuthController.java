package com.weslie.portfolio.controller.auth;

import com.weslie.portfolio.api.APIConstants;
import com.weslie.portfolio.dto.auth.AdminResponse;
import com.weslie.portfolio.dto.auth.CsrfResponse;
import com.weslie.portfolio.dto.auth.LoginRequest;
import com.weslie.portfolio.service.auth.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(APIConstants.AUTH)
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @GetMapping("/csrf")
    public ResponseEntity<CsrfResponse> csrf(CsrfToken csrf) {
        return ResponseEntity.ok(new CsrfResponse(csrf.getHeaderName(), csrf.getToken()));
    }

    @PostMapping("/login")
    public ResponseEntity<AdminResponse> login(@Valid @RequestBody LoginRequest credentials,
                                               HttpServletRequest request, HttpServletResponse response) {
        return ResponseEntity.ok(authService.login(credentials, request, response));
    }

    @GetMapping("/me")
    public ResponseEntity<AdminResponse> me(Authentication authentication) {
        return ResponseEntity.ok(authService.me(authentication));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication authentication, HttpServletRequest request,
                                       HttpServletResponse response) {
        authService.logout(authentication, request, response);
        return ResponseEntity.noContent().build();
    }
}
