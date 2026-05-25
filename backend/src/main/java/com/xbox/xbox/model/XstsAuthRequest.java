package com.xbox.xbox.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class XstsAuthRequest {
    @JsonProperty("Properties")
    private XstsProperties properties;
    @JsonProperty("RelyingParty")
    private String relyingParty;
    @JsonProperty("TokenType")
    private String tokenType;
    @JsonProperty("DisplayClaims")
    private Object displayClaims;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class XstsProperties {
        @JsonProperty("SandboxId")
        private String sandboxId;
        @JsonProperty("UserTokens")
        private String[] userTokens;
        @JsonProperty("AuthMethod")
        private String authMethod; // Typically "XBL3.0"
        @JsonProperty("SiteName")
        private String siteName; // Optional, can be derived
        @JsonProperty("RpsTicket")
        private String rpsTicket; // Only used for initial auth (U Token)
    }
}
