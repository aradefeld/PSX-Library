package com.xbox.xbox.model;

import lombok.Data;

@Data
public class XboxCallbackRequest {
    private String code;
    private String idToken;
    private String state; // Include state for security if needed
}
