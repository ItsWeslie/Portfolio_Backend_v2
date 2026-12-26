package com.weslie.portfolio.dto.profile;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProfileRequest(
        @NotBlank
        @Size(max = 150)
        String fullName,
        @Size(max = 150)
        String designation,
        @Size(max = 20000)
        String bio,
        @Email
        @Size(max = 254)
        String email,
        @Size(max = 255)
        String location,
        @Positive
        Long imageId
) {}
