package com.xbox.xbox.service;

import org.springframework.stereotype.Service;
import java.time.OffsetDateTime;
import com.xbox.xbox.model.User;
import com.xbox.xbox.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User findOrCreateUserByXuid(String xuid, String gamertag, String gamerpicUrl) {
        return userRepository.findByXuid(xuid)
            .map(user -> {
                // if data is old, refresh from Xbox values
                if (user.getUpdatedAt().isBefore(OffsetDateTime.now().minusMinutes(2))) {
                    user.setUsername(gamertag);
                    user.setGamerpicUrl(gamerpicUrl);
                    user.setUpdatedAt(OffsetDateTime.now());
                    return userRepository.save(user);
                }
                return user;
            })
            .orElseGet(() -> {
                User user = new User();
                user.setId(xuid);
                user.setXuid(xuid);
                user.setUsername(gamertag);
                user.setGamerpicUrl(gamerpicUrl);
                user.setUpdatedAt(OffsetDateTime.now());
                return userRepository.save(user);
            });
    }

    public User linkSteamId(String xuid, String steamId) {
        return userRepository.findByXuid(xuid)
            .map(user -> {
                user.setSteamId(steamId);
                user.setUpdatedAt(OffsetDateTime.now());
                return userRepository.save(user);
            })
            .orElseGet(() -> {
                User user = new User();
                user.setId(xuid);
                user.setXuid(xuid);
                user.setSteamId(steamId);
                user.setUpdatedAt(OffsetDateTime.now());
                return userRepository.save(user);
            });
    }

    /**
     * Cross-links Xbox and Steam profiles while keeping separate rows:
     * - Xbox row gets steam_id
     * - Steam row gets xuid
     */
    public void linkProfilesBidirectional(String xuid, String steamId) {
        System.out.println("Linking profiles bidirectional: XUID=" + xuid + ", SteamID=" + steamId);
        OffsetDateTime now = OffsetDateTime.now();

        try {
            User xboxUser = userRepository.findByXuid(xuid)
                .orElseGet(() -> {
                    System.out.println("Creating new Xbox user row for XUID=" + xuid);
                    User created = new User();
                    created.setId(xuid);
                    created.setXuid(xuid);
                    created.setUpdatedAt(now);
                    return created;
                });
            xboxUser.setXuid(xuid);
            xboxUser.setSteamId(steamId);
            xboxUser.setUpdatedAt(now);
            userRepository.save(xboxUser);
            System.out.println("Saved Xbox user row: " + xboxUser.getId());

            User steamUser = userRepository.findBySteamId(steamId)
                .orElseGet(() -> {
                    System.out.println("Creating new Steam user row for SteamID=" + steamId);
                    User created = new User();
                    created.setId(steamId);
                    created.setSteamId(steamId);
                    created.setUpdatedAt(now);
                    return created;
                });
            steamUser.setSteamId(steamId);
            steamUser.setXuid(xuid);
            steamUser.setUpdatedAt(now);
            userRepository.save(steamUser);
            System.out.println("Saved Steam user row: " + steamUser.getId());
        } catch (Exception e) {
            System.err.println("Error in linkProfilesBidirectional: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    public String getSteamIdByXuid(String xuid) {
        return userRepository.findByXuid(xuid)
            .map(User::getSteamId)
            .orElse(null);
    }

    public User findOrCreateUserBySteamId(String steamId, String username, String gamerpicUrl) {
        return userRepository.findBySteamId(steamId)
            .map(user -> {
                if (user.getUpdatedAt().isBefore(OffsetDateTime.now().minusMinutes(2))) {
                    user.setUsername(username);
                    user.setGamerpicUrl(gamerpicUrl);
                    user.setUpdatedAt(OffsetDateTime.now());
                    return userRepository.save(user);
                }
                return user;
            })
            .orElseGet(() -> {
                User user = new User();
                user.setId(steamId);
                user.setSteamId(steamId);
                user.setUsername(username);
                user.setGamerpicUrl(gamerpicUrl);
                user.setUpdatedAt(OffsetDateTime.now());
                return userRepository.save(user);
            });
    }
}