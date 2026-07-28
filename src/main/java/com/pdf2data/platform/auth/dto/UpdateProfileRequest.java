package com.pdf2data.platform.auth.dto;

import lombok.Data;

@Data
public class UpdateProfileRequest {
    private String username;
    private String profilePicture;
}
