package com.xbox.xbox.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class XboxAuthRequest {
    @JsonProperty("Properties")
    private Properties properties;
    @JsonProperty("RelyingParty")
    private String relyingParty;
    @JsonProperty("TokenType")
    private String tokenType;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Properties {
        @JsonProperty("AuthMethod")
        private String authMethod;
        @JsonProperty("SiteName")
        private String siteName;
        @JsonProperty("RpsTicket")
        private String rpsTicket;
    }
}
