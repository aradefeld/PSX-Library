package com.xbox.xbox.util;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Resolves a decimal "titleId" for {@code achievements.xboxlive.com/.../achievements?titleId=...}
 * from title-hub fields or from the Microsoft SCID / modern title UUID.
 */
public final class XboxLiveTitleIdUtil {

    private XboxLiveTitleIdUtil() {
    }

    /**
     * Many Xbox Live SCIDs are shaped like
     * {@code 00000000-0000-0000-0000-0000????????} with the last 8 hex digits encoding the
     * legacy 32-bit title id (e.g. Fortnite / Microsoft Store titles).
     */
    /**
     * Same values {@link com.xbox.xbox.service.XboxLiveService#getGameDetailsAndAchievements} uses from title hub
     * (the achievements API may reject a different id, e.g. the last-8-hex-SCID guess).
     */
    public static String decimalTitleIdFromTitleHubNode(JsonNode titleNode) {
        if (titleNode == null || titleNode.isMissingNode()) {
            return null;
        }
        if (titleNode.has("titleId") && !titleNode.get("titleId").isNull()) {
            JsonNode t = titleNode.get("titleId");
            if (t.isNumber()) {
                if (t.isIntegralNumber()) {
                    return t.asText().trim();
                }
            } else {
                String norm = normalizeFromTitleNodeTitleIdString(t.asText(""));
                if (norm != null) {
                    return norm;
                }
            }
        }
        if (titleNode.has("id") && !titleNode.get("id").isNull()) {
            JsonNode t = titleNode.get("id");
            if (t.isNumber() && t.isIntegralNumber()) {
                return t.asText().trim();
            }
            String s = t.asText("").trim();
            if (s.length() == 36 && s.chars().filter(c -> c == '-').count() == 4) {
                return null;
            }
            return normalizeFromTitleNodeTitleIdString(s);
        }
        return null;
    }

    public static String decimalTitleIdFromScidHeuristic(String scid) {
        if (scid == null) {
            return null;
        }
        String t = scid.trim();
        if (t.length() < 8 || !t.contains("-")) {
            return null;
        }
        String noDash = t.replace("-", "");
        if (noDash.length() < 8 || !noDash.matches("(?i)[0-9A-F]+")) {
            return null;
        }
        String last8 = noDash.substring(noDash.length() - 8);
        if (last8.equalsIgnoreCase("00000000")) {
            return null;
        }
        if (!last8.matches("(?i)[0-9A-F]{8}")) {
            return null;
        }
        long n = Long.parseLong(last8, 16) & 0xFFFF_FFFFL;
        if (n == 0) {
            return null;
        }
        return String.valueOf(n);
    }

    public static String normalizeFromTitleNodeTitleIdString(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (s.length() == 36 && s.chars().filter(c -> c == '-').count() == 4) {
            return null;
        }
        if (s.matches("^[0-9]+$")) {
            return s;
        }
        if (s.length() > 2 && s.regionMatches(true, 0, "0x", 0, 2)) {
            String hex = s.substring(2);
            if (hex.matches("(?i)[0-9A-F]+")) {
                return String.valueOf(Long.parseUnsignedLong(hex, 16) & 0xFFFF_FFFFL);
            }
        }
        if (s.matches("(?i)[0-9A-F]{4,8}")) {
            return String.valueOf(Long.parseLong(s, 16) & 0xFFFF_FFFFL);
        }
        return null;
    }
}
