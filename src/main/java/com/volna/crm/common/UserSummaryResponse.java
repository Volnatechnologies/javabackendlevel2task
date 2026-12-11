package com.volna.crm.common;

import com.volna.crm.user.User;
import com.volna.crm.user.UserRole;

import java.util.UUID;

public record UserSummaryResponse(
        UUID id,
        String email,
        UserRole role
) {
    public static UserSummaryResponse from(User user) {
        if (user == null) {
            return null;
        }
        return new UserSummaryResponse(user.getId(), user.getEmail(), user.getRole());
    }
}