package com.jobflow.dto;

public record UserDto(
        Long id,
        String email,
        String fullName,
        String role,
        boolean demoModeEnabled
) {
}
