package com.researchmind.api.model;

import java.util.List;

public record AuthResponse(
        String token,
        UserProfile user,
        List<String> roles
) {
}
