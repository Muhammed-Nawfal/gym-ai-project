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

    /**
     * Regression: the leg workout card kept re-appearing under every later reply, because the plan stayed in the
     * session state after it was shown. Only a plan that is new in this turn may be attached to the reply.
     */
    @Test
    void anOldPlanIsNotAttachedToLaterReplies() throws Exception {
        com.google.adk.sessions.InMemorySessionService sessions = new com.google.adk.sessions.InMemorySessionService();
        Session s = sessions.createSession("app", "u", new java.util.concurrent.ConcurrentHashMap<>(Map.of("userId", "1")), "c").blockingGet();

        Object legPlan = Map.of("workouts", List.of("legs"));
        java.util.concurrent.ConcurrentHashMap<String, Object> delta = new java.util.concurrent.ConcurrentHashMap<>();
        delta.put("proposedWorkoutPlan", legPlan);
        sessions.appendEvent(s, Event.builder().id(Event.generateEventId()).author("jack")
            .actions(com.google.adk.events.EventActions.builder().stateDelta(delta).build()).build()).blockingGet();

        // Turn 1 (the leg plan is proposed): nothing before, plan after -> attached.
        Object before1 = null;
        Object after1 = sessions.getSession("app", "u", "c", java.util.Optional.empty()).blockingGet().state().get("proposedWorkoutPlan");
        assertSame(legPlan, GymAgentService.newThisTurn(before1, after1));

        // Turn 2 (an abs question, no new plan): the leg plan is still in the stored state, but is not new.
        Object before2 = sessions.getSession("app", "u", "c", java.util.Optional.empty()).blockingGet().state().get("proposedWorkoutPlan");
        Object after2 = sessions.getSession("app", "u", "c", java.util.Optional.empty()).blockingGet().state().get("proposedWorkoutPlan");
        assertEquals(null, GymAgentService.newThisTurn(before2, after2));

        // Turn 3 (an abs plan is proposed): a different object -> attached.
        Object absPlan = Map.of("workouts", List.of("abs"));
        delta.clear();
        delta.put("proposedWorkoutPlan", absPlan);
        Object before3 = sessions.getSession("app", "u", "c", java.util.Optional.empty()).blockingGet().state().get("proposedWorkoutPlan");
        sessions.appendEvent(s, Event.builder().id(Event.generateEventId()).author("jack")
            .actions(com.google.adk.events.EventActions.builder().stateDelta(delta).build()).build()).blockingGet();
        Object after3 = sessions.getSession("app", "u", "c", java.util.Optional.empty()).blockingGet().state().get("proposedWorkoutPlan");
        assertSame(absPlan, GymAgentService.newThisTurn(before3, after3));
    }
}
