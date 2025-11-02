package net.onewaycraft.oneWayClan.util;

import java.util.List;
import java.util.regex.Pattern;

public final class ClanValidator {

    private ClanValidator() {}

    public static boolean isValidTag(String tag, int minLength, int maxLength) {
        if (tag == null) return false;
        String regex = "^[A-Z]{" + minLength + "," + maxLength + "}$";
        return tag.matches(regex);
    }

    public static boolean isBlocked(String tag, List<String> blockedPatterns) {
        if (tag == null || blockedPatterns == null) return false;
        for (String blocked : blockedPatterns) {
            try {
                Pattern pattern = Pattern.compile(blocked, Pattern.CASE_INSENSITIVE);
                if (pattern.matcher(tag).find()) {
                    return true;
                }
            } catch (java.util.regex.PatternSyntaxException ignored) {}
        }
        return false;
    }
}
