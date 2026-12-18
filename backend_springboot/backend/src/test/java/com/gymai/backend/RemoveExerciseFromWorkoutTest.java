package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymai.backend.entity.Exercise;
import com.gymai.backend.entity.User;
import com.gymai.backend.entity.Workout;
import com.gymai.backend.entity.WorkoutEntry;

import jakarta.persistence.EntityManager;

/**
 * Removing an exercise while working out: either from this session only, or from the saved workout too.
 */
class RemoveExerciseFromWorkoutTest extends AbstractApiTest {

    @Autowired EntityManager em;

    User user;
    Exercise bench;
    Exercise squat;
    Workout workout;

    @BeforeEach
    void setUp() {
        user = newUser("Lifter");
        bench = newExercise("Bench Press", null);
        squat = newExercise("Squat", null);
        workout = newWorkout(user, "Chest and Legs", false);
        addToWorkout(workout, bench, 0);
        addToWorkout(workout, squat, 1);
    }

    private JsonNode send(User as, MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        // Real requests each get a fresh persistence context; tests share one transaction, so emulate that.
        em.flush();
        em.clear();
        String body = mvc.perform(request.header("Authorization", bearer(as)).contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().is(expectedStatus))
            .andReturn().getResponse().getContentAsString();
        return body.isBlank() ? null : json.readTree(body);
    }

    private JsonNode startSession(Workout w) throws Exception {
        return send(user, post("/api/workout-sessions/start")
            .content("{\"userId\":%d,\"workoutId\":%d}".formatted(user.getId(), w.getId())), 200);
    }

    private long entryExerciseId(JsonNode session, String exerciseName) {
        for (JsonNode ex : session.get("exercises")) {
            if (exerciseName.equals(ex.get("exerciseName").asText())) {
                return ex.get("workoutEntryExerciseId").asLong();
            }
        }
        throw new AssertionError(exerciseName + " is not in the session");
    }

    private List<String> savedWorkoutExercises(Workout w) {
        em.flush();
        em.clear();
        return workoutExercises.findByWorkoutIdOrderByOrderIndexAsc(w.getId()).stream()
            .map(we -> we.getExercise().getName()).toList();
    }

    private List<String> sessionExercises(long entryId) {
        em.flush();
        em.clear();
        return entryExercises.findByWorkoutEntryIdOrderByOrderIndexAsc(entryId).stream()
            .map(ex -> ex.getExercise().getName()).toList();
    }

    @Test
    void byDefaultOnlyThisSessionLosesTheExercise() throws Exception {
        JsonNode session = startSession(workout);
        long entryId = session.get("workoutEntryId").asLong();

        send(user, delete("/api/workout-sessions/exercises/" + entryExerciseId(session, "Bench Press")), 204);

        assertEquals(List.of("Squat"), sessionExercises(entryId));
        assertEquals(List.of("Bench Press", "Squat"), savedWorkoutExercises(workout));
    }

    @Test
    void askingForItAlsoRemovesTheExerciseFromTheSavedWorkout() throws Exception {
        JsonNode session = startSession(workout);
        long entryId = session.get("workoutEntryId").asLong();

        send(user, delete("/api/workout-sessions/exercises/" + entryExerciseId(session, "Bench Press") + "?removeFromWorkout=true"), 204);

        assertEquals(List.of("Squat"), sessionExercises(entryId));
        assertEquals(List.of("Squat"), savedWorkoutExercises(workout));

        // Finishing the workout writes the session back to the saved workout. The removed exercise must stay gone.
        send(user, post("/api/workout-sessions/%d/finish-workout".formatted(entryId)), 204);
        assertEquals(List.of("Squat"), savedWorkoutExercises(workout));
    }

    @Test
    void removingFromTheWorkoutWorksForAnExerciseAddedMidSession() throws Exception {
        JsonNode session = startSession(workout);
        long entryId = session.get("workoutEntryId").asLong();
        Exercise curl = newExercise("Curl", null);

        JsonNode added = send(user, post("/api/workout-sessions/%d/add-exercise".formatted(entryId))
            .content("{\"exerciseId\":%d,\"orderIndex\":2,\"targetSets\":3,\"targetReps\":10,\"restSeconds\":60}".formatted(curl.getId())), 200);

        // It was never in the saved workout, so there is nothing to delete there, and that is not an error.
        send(user, delete("/api/workout-sessions/exercises/%d?removeFromWorkout=true".formatted(added.get("workoutEntryExerciseId").asLong())), 204);

        assertEquals(List.of("Bench Press", "Squat"), sessionExercises(entryId));
        assertEquals(List.of("Bench Press", "Squat"), savedWorkoutExercises(workout));
    }

    @Test
    void anotherUserCannotTouchEitherTheSessionOrTheSavedWorkout() throws Exception {
        JsonNode session = startSession(workout);
        long entryId = session.get("workoutEntryId").asLong();
        User other = newUser("Other");

        send(other, delete("/api/workout-sessions/exercises/" + entryExerciseId(session, "Bench Press") + "?removeFromWorkout=true"), 404);

        assertEquals(List.of("Bench Press", "Squat"), sessionExercises(entryId));
        assertEquals(List.of("Bench Press", "Squat"), savedWorkoutExercises(workout));
    }

    @Test
    void aPredefinedWorkoutCannotBeChangedThisWay() throws Exception {
        Workout preset = newWorkout(newUser("Coach"), "Preset Push", true);
        addToWorkout(preset, bench, 0);
        WorkoutEntry entry = newSession(user, preset);
        long entryExerciseId = addToSession(entry, bench).getId();

        // Refused as a whole: the session keeps the exercise too, so the user isn't left half-done.
        send(user, delete("/api/workout-sessions/exercises/%d?removeFromWorkout=true".formatted(entryExerciseId)), 400);
        assertEquals(List.of("Bench Press"), sessionExercises(entry.getId()));
        assertEquals(List.of("Bench Press"), savedWorkoutExercises(preset));

        // Removing it from just this session is still fine.
        send(user, delete("/api/workout-sessions/exercises/%d".formatted(entryExerciseId)), 204);
        assertEquals(List.of(), sessionExercises(entry.getId()));
        assertEquals(List.of("Bench Press"), savedWorkoutExercises(preset));
    }

    @Test
    void aFinishedSessionCannotBeChanged() throws Exception {
        JsonNode session = startSession(workout);
        long entryId = session.get("workoutEntryId").asLong();
        long benchEntryExercise = entryExerciseId(session, "Bench Press");
        send(user, post("/api/workout-sessions/%d/finish-workout".formatted(entryId)), 204);

        // 409 is how the app reports "not allowed in this state" everywhere (see GlobalExceptionHandler).
        send(user, delete("/api/workout-sessions/exercises/%d?removeFromWorkout=true".formatted(benchEntryExercise)), 409);

        assertEquals(List.of("Bench Press", "Squat"), savedWorkoutExercises(workout));
    }
}
