package com.weslie.portfolio.security;

import com.weslie.portfolio.model.Admin;
import com.weslie.portfolio.repository.AdminRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AdminDetailsService implements UserDetailsService {

    private final AdminRepo admins;

    @Override
    public UserDetails loadUserByUsername(String email) {
        Admin admin = admins.findByEmail(email)
                .filter(Admin::isEnabled)
                .orElseThrow(() -> new UsernameNotFoundException("Admin unavailable"));

        return User
                .withUsername(admin.getEmail())
                .password(admin.getPasswordHash())
                .roles("ADMIN")
                .build();
    }
}
