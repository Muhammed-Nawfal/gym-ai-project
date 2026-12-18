package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.google.adk.events.Event;
import com.google.adk.sessions.Session;
import com.gymai.backend.service.GymAgentService;
import com.gymai.backend.service.GymAgentService.ChatTurn;

/**
 * Jack's chat memory lives in RAM and is lost when the server restarts. These tests cover rebuilding it from the
 * messages saved in the database. No call is made to Gemini.
 */
class JackMemoryRestoreTest extends AbstractApiTest {

    @Autowired GymAgentService agent;

    private static String text(Event e) {
        return e.content().flatMap(c -> c.parts()).map(p -> p.get(0).text().orElse("")).orElse("");
    }

    @Test
    void aLostSessionIsRebuiltFromTheSavedMessages() {
        String sessionId = "restore-1";
        List<ChatTurn> saved = List.of(
            new ChatTurn(true, "Build me a leg day"),
            new ChatTurn(false, "Here is a plan: | # | Exercise | ... Want me to set it up?"),
            new ChatTurn(true, "ok"),
            new ChatTurn(false, ""),                       // a failed turn saved an empty reply: must be skipped
            new ChatTurn(true, "Where is it?"));

        Session session = agent.openSession("42", sessionId, Map.of("userId", "42"), () -> saved);

        List<Event> events = session.events();
        assertEquals(4, events.size());
        assertEquals("Build me a leg day", text(events.get(0)));
        assertEquals("user", events.get(0).author());
        assertTrue(text(events.get(1)).startsWith("Here is a plan"));
        assertEquals("model", events.get(1).content().get().role().get());
        assertEquals("Where is it?", text(events.get(3)));
        assertEquals("42", session.state().get("userId"));
    }

    @Test
    void aLiveSessionIsReusedAndTheDatabaseIsNotReadAgain() {
        String sessionId = "restore-2";
        Session first = agent.openSession("43", sessionId, Map.of("userId", "43"),
            () -> List.of(new ChatTurn(true, "hello")));
        assertEquals(1, first.events().size());

        Session again = agent.openSession("43", sessionId, Map.of("userId", "43"), () -> {
            throw new AssertionError("history must not be loaded when the session is still alive");
        });

        assertEquals(1, again.events().size());
        assertSame(first.id(), again.id());
    }
}
