package com.xbox.xbox.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class XboxAuthResponse {
    @JsonProperty("IssueInstant")
    private String issueInstant;
    @JsonProperty("NotAfter")
    private String notAfter;
    @JsonProperty("Token")
    private String token; // This will be our XSTS token
    @JsonProperty("DisplayClaims")
    private DisplayClaims displayClaims;
    @JsonProperty("RelyingParty")
    private String relyingParty;
    @JsonProperty("TokenType")
    private String tokenType;

    @Data
    public static class DisplayClaims {
        @JsonProperty("xui")
        private Xui[] xui;
    }

    @Data
    public static class Xui {
        private String uhs;
        private String xid;
    }
}
