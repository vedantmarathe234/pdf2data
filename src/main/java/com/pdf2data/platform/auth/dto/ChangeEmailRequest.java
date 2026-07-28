package com.pdf2data.platform.auth.dto;

import lombok.Data;

@Data
public class ChangeEmailRequest {
    private String newEmail;
    private String password;
}