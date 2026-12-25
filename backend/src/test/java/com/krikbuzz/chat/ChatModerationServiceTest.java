package com.krikbuzz.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatModerationServiceTest {

    private final ChatModerationService service = new ChatModerationService();

    @Test
    void allowsNormalMessage() {
        assertTrue(service.isAllowed("Great shot by the batter!"));
    }

    @Test
    void rejectsBlockedWords() {
        assertFalse(service.isAllowed("That was SHIT"));
        assertFalse(service.isAllowed("What the fuck"));
        assertFalse(service.isAllowed("You are a bastard"));
    }

    @Test
    void doesNotRejectBlockedWordInsideAnotherWord() {
        assertTrue(service.isAllowed("This is an assessment"));
        assertTrue(service.isAllowed("The classic"));
    }

    @Test
    void allowsEmptyInputAtServiceLayer() {
        // Request validation is handled by ChatController.
        assertTrue(service.isAllowed(""));
    }
}
