package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import com.gymai.backend.entity.Exercise;
import com.gymai.backend.entity.User;
import com.gymai.backend.entity.Workout;

/** The core loop a user goes through: pick a workout, log sets, finish, see it on the dashboard. */
class WorkoutFlowTest extends AbstractApiTest {

    @Autowired EntityManager em;

    User user;
    Exercise bench;
    Workout workout;

    @BeforeEach
    void setUp() {
        user = newUser("Lifter");
        bench = newExercise("Bench Press", null);
        workout = newWorkout(user, "My Push", false);
        addToWorkout(workout, bench, 0);
    }

    private JsonNode send(MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        // Each real request runs in its own transaction with a fresh persistence context.
        // Tests share one transaction, so emulate that by flushing and clearing between requests.
        em.flush();
        em.clear();
        String body = mvc.perform(request.header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().is(expectedStatus))
            .andReturn().getResponse().getContentAsString();
        return body.isBlank() ? null : json.readTree(body);
    }

    @Test
    void logAWorkoutFromStartToFinishAndSeeItEverywhere() throws Exception {
        JsonNode session = send(post("/api/workout-sessions/start")
            .content("{\"userId\":%d,\"workoutId\":%d}".formatted(user.getId(), workout.getId())), 200);
        long entryId = session.get("workoutEntryId").asLong();
        JsonNode firstExercise = session.get("exercises").get(0);
        long entryExerciseId = firstExercise.get("workoutEntryExerciseId").asLong();

        // The session is "active" until it's finished.
        send(get("/api/workout-sessions/user/%d/active".formatted(user.getId())), 200);

        JsonNode set = send(post("/api/workout-sessions/%d/add-set".formatted(entryExerciseId)), 200);
        send(put("/api/workout-sessions/%d/update-set".formatted(set.get("id").asLong()))
            .content("{\"weight\":100.0,\"reps\":5,\"completed\":true}"), 200);

        send(post("/api/workout-sessions/%d/finish-workout".formatted(entryId)), 204);

        // Dashboard numbers the home screen reads.
        assertEquals(1, send(get("/api/workout-sessions/user/%d/history".formatted(user.getId())), 200).size());
        em.flush();
        em.clear();
        assertEquals("1", mvc.perform(get("/api/workout-entry/count/%d".formatted(user.getId())).header("Authorization", bearer(user)))
            .andReturn().getResponse().getContentAsString());
        JsonNode prs = send(get("/api/personal-records/user/%d".formatted(user.getId())), 200);
        assertEquals(1, prs.size());
        assertEquals(100.0, prs.get(0).get("weight").asDouble());
        assertEquals(5, prs.get(0).get("reps").asInt());

        // Once finished it is no longer the active session.
        send(get("/api/workout-sessions/user/%d/active".formatted(user.getId())), 404);
    }

    @Test
    void aWorkoutWithLoggedSessionsCannotBeDeletedButExplainsWhy() throws Exception {
        newSession(user, workout);

        mvc.perform(delete("/api/workout/%d".formatted(workout.getId())).header("Authorization", bearer(user)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("history")));
        assertTrue(workouts.existsById(workout.getId()));
    }

    @Test
    void discardingASessionRemovesIt() throws Exception {
        JsonNode session = send(post("/api/workout-sessions/start")
            .content("{\"userId\":%d,\"workoutId\":%d}".formatted(user.getId(), workout.getId())), 200);
        long entryId = session.get("workoutEntryId").asLong();

        send(delete("/api/workout-sessions/%d/discard".formatted(entryId)), 204);
        send(get("/api/workout-sessions/user/%d/active".formatted(user.getId())), 404);
        assertTrue(entries.findById(entryId).isEmpty());
    }
}
