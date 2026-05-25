package com.xbox.xbox.controller;

import com.xbox.xbox.model.MicrosoftTokenResponse;
import com.xbox.xbox.model.XboxAuthResponse;
import com.xbox.xbox.model.XboxCallbackRequest;
import com.xbox.xbox.repository.CachedXboxDataRepository;
import com.xbox.xbox.service.LibraryService;
import com.xbox.xbox.service.SteamAchievementService;
import com.xbox.xbox.service.SteamFriendService;
import com.xbox.xbox.service.UserService;
import com.xbox.xbox.service.XboxLiveService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import reactor.core.publisher.Mono;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class XboxAuthControllerTest {

    private XboxLiveService xboxLiveService;
    private UserService userService;
    private LibraryService libraryService;
    private SteamAchievementService steamAchievementService;
    private SteamFriendService steamFriendService;
    private CachedXboxDataRepository cachedXboxDataRepository;
    private XboxAuthController controller;

    @BeforeEach
    void setUp() {
        xboxLiveService = org.mockito.Mockito.mock(XboxLiveService.class);
        userService = org.mockito.Mockito.mock(UserService.class);
        libraryService = org.mockito.Mockito.mock(LibraryService.class);
        steamAchievementService = org.mockito.Mockito.mock(SteamAchievementService.class);
        steamFriendService = org.mockito.Mockito.mock(SteamFriendService.class);
        cachedXboxDataRepository = org.mockito.Mockito.mock(CachedXboxDataRepository.class);
        controller = new XboxAuthController(
                xboxLiveService,
                userService,
                libraryService,
                steamAchievementService,
                steamFriendService,
                cachedXboxDataRepository);
    }

    @Test
    void callbackReturnsBadRequestWhenCodeIsMissing() {
        XboxCallbackRequest request = new XboxCallbackRequest();
        request.setCode("");

        ResponseEntity<Map<String, String>> response = controller.xboxOAuth2Callback(request).block();

        assertNotNull(response);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertNotNull(response.getBody().get("error"));
    }

    @Test
    void callbackReturnsOkAndRedirectWhenCodeIsPresent() {
        when(xboxLiveService.exchangeCodeForTokens("test-code"))
                .thenReturn(Mono.just(TestFixtures.microsoftTokenResponse("ms-access-token")));
        when(xboxLiveService.authenticateXBL("ms-access-token"))
                .thenReturn(Mono.just(TestFixtures.xblTokenResponse("xbl-token")));
        when(xboxLiveService.authorizeXSTS("xbl-token"))
                .thenReturn(Mono.just(TestFixtures.xstsResponse("xsts-token", "uhs-1", "xuid-1")));
        when(xboxLiveService.getUserProfile("xuid-1", "uhs-1", "xsts-token"))
                .thenReturn(Mono.just(TestFixtures.profileJson("TestTag", "https://example.com/pic.png")));

        XboxCallbackRequest request = new XboxCallbackRequest();
        request.setCode("test-code");

        ResponseEntity<Map<String, String>> response = controller.xboxOAuth2Callback(request).block();

        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(
                "http://localhost:5173/dashboard?xsts_token=xsts-token&xuid=xuid-1&uhs=uhs-1",
                response.getHeaders().getFirst("Location"));
        assertEquals("Authentication successful", response.getBody().get("message"));

        verify(userService).findOrCreateUserByXuid("xuid-1", "TestTag", "https://example.com/pic.png");
    }

    @Test
    void recommendationsUsesLibraryServiceAndReturnsJson() {
        when(libraryService.getRecommendedGames("xuid-1", "Action", "playtime"))
                .thenReturn(Mono.just("{\"titles\":[{\"name\":\"Halo\"}]}"));

        ResponseEntity<String> response = controller
                .getRecommendations("xuid-1", "Action", "playtime")
                .block();

        assertNotNull(response);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("{\"titles\":[{\"name\":\"Halo\"}]}", response.getBody());
    }

    static class TestFixtures {
        static MicrosoftTokenResponse microsoftTokenResponse(String accessToken) {
            MicrosoftTokenResponse response = new MicrosoftTokenResponse();
            response.setAccessToken(accessToken);
            return response;
        }

        static XboxAuthResponse xblTokenResponse(String token) {
            XboxAuthResponse response = new XboxAuthResponse();
            response.setToken(token);
            return response;
        }

        static XboxAuthResponse xstsResponse(String token, String uhs, String xid) {
            XboxAuthResponse response = new XboxAuthResponse();
            response.setToken(token);

            XboxAuthResponse.DisplayClaims claims = new XboxAuthResponse.DisplayClaims();
            XboxAuthResponse.Xui xui = new XboxAuthResponse.Xui();
            xui.setUhs(uhs);
            xui.setXid(xid);
            claims.setXui(new XboxAuthResponse.Xui[]{xui});
            response.setDisplayClaims(claims);
            return response;
        }

        static String profileJson(String gamertag, String pic) {
            return "{\"profileUsers\":[{\"settings\":["
                    + "{\"id\":\"Gamertag\",\"value\":\"" + gamertag + "\"},"
                    + "{\"id\":\"GameDisplayPicRaw\",\"value\":\"" + pic + "\"}"
                    + "]}]}";
        }
    }
}
