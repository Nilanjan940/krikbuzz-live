package com.krikbuzz.chat;

import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ChatModerationService {

    private static final Set<String> BLOCKED_WORDS = Set.of(
        "fuck", "fucking", "shit", "bitch", "asshole",
        "bastard", "motherfucker"
    );

    public boolean isAllowed(String message) {
        String normalized = message.toLowerCase(Locale.ROOT);

        for (String word : BLOCKED_WORDS) {
            Pattern pattern = Pattern.compile(
                "(?<![a-z0-9])" + Pattern.quote(word) + "(?![a-z0-9])"
            );

            if (pattern.matcher(normalized).find()) {
                return false;
            }
        }

        return true;
    }
}