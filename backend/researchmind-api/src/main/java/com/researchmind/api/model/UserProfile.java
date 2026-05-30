package com.researchmind.api.model;

public record UserProfile(
        String id,
        String name,
        String email,
        String role,
        String primaryGoal
) {
}
