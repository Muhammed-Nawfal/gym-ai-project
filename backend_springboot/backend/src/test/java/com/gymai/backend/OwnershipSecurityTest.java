package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.gymai.backend.entity.Exercise;
import com.gymai.backend.entity.User;
import com.gymai.backend.entity.Workout;
import com.gymai.backend.entity.WorkoutEntry;
import com.gymai.backend.entity.WorkoutEntryExercise;
import com.gymai.backend.entity.WorkoutEntrySet;
import com.gymai.backend.entity.WorkoutExercise;

/**
 * "Can user A touch user B's data?" - the answer must always be no.
 *
 * User A is the attacker, user B the victim. Every test sends A's real JWT.
 *  - a userId in the URL that isn't A's own          -> 403
 *  - a record id that belongs to B (or doesn't exist) -> 404
 * and afterwards B's data must still be intact.
 */
class OwnershipSecurityTest extends AbstractApiTest {

    User a, b, system;
    Exercise builtIn, bExercise, benchPress;
    Workout aWorkout, bWorkout, template;
    WorkoutExercise bWorkoutExercise, templateExercise;
    WorkoutEntry bSession;
    WorkoutEntryExercise bSessionExercise;
    WorkoutEntrySet bSet;

    @BeforeEach
    void setUp() {
        a = newUser("Alice");
        b = newUser("Bob");
        system = newUser("System");

        builtIn = newExercise("Built-in Squat", null);
        benchPress = newExercise("Bench Press", null);
        bExercise = newExercise("Bobs Secret Curl", b);

        aWorkout = newWorkout(a, "Alice Push", false);
        bWorkout = newWorkout(b, "Bob Push", false);
        bWorkoutExercise = addToWorkout(bWorkout, benchPress, 0);

        template = newWorkout(system, "Starter Template", true);
        templateExercise = addToWorkout(template, benchPress, 0);

        bSession = newSession(b, bWorkout);
        bSessionExercise = addToSession(bSession, benchPress);
        bSet = addSet(bSessionExercise, 1);
    }

    // ---------------------------------------------------------------- helpers

    private ResultActions asA(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", bearer(a)));
    }

    private MockHttpServletRequestBuilder jsonBody(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    // ------------------------------------------- not logged in / bad token

    @ParameterizedTest
    @ValueSource(strings = {"/api/users/me", "/api/workout/predefined", "/api/exercise", "/api/chats", "/api/insights"})
    void anonymousRequestsAreRejected(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().is4xxClientError());
    }

    @Test
    void garbageTokenIsRejected() throws Exception {
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer not.a.real.token"))
            .andExpect(status().is4xxClientError());
    }

    // ------------------------------------- another user's id in the URL -> 403

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/users/%d",
        "/api/personal-records/user/%d",
        "/api/personal-records/user/%d/stats",
        "/api/workout-sessions/user/%d/history",
        "/api/workout-sessions/user/%d/active",
        "/api/workout-entry/user/%d",
        "/api/workout-entry/count/%d",
        "/api/workout/user/%d",
        "/api/user-exercise/user/%d",
    })
    void cannotReadAnotherUsersDataByUserId(String template) throws Exception {
        asA(get(template.formatted(b.getId()))).andExpect(status().isForbidden());
    }

    @Test
    void cannotReadAnotherUsersPerExerciseData() throws Exception {
        asA(get("/api/personal-records/user/%d/exercise/%d/history".formatted(b.getId(), benchPress.getId())))
            .andExpect(status().isForbidden());
        asA(get("/api/user-exercise/user/%d/exercise/%d/previous-performance".formatted(b.getId(), benchPress.getId())))
            .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/users/%d",
        "/api/personal-records/user/%d",
        "/api/personal-records/user/%d/stats",
        "/api/workout-sessions/user/%d/history",
        "/api/workout-entry/user/%d",
        "/api/workout-entry/count/%d",
        "/api/workout/user/%d",
        "/api/user-exercise/user/%d",
    })
    void canStillReadOwnDataByUserId(String template) throws Exception {
        asA(get(template.formatted(a.getId()))).andExpect(status().isOk());
    }

    @Test
    void ownActiveSessionIsVisibleToTheOwnerOnly() throws Exception {
        // Bob can see his own in-progress session...
        mvc.perform(get("/api/workout-sessions/user/%d/active".formatted(b.getId())).header("Authorization", bearer(b)))
            .andExpect(status().isOk());
        // ...Alice has none of her own: a plain 404, not a server error.
        asA(get("/api/workout-sessions/user/%d/active".formatted(a.getId()))).andExpect(status().isNotFound());
    }

    @Test
    void cannotStartASessionAsSomeoneElse() throws Exception {
        asA(jsonBody(post("/api/workout-sessions/start"),
            "{\"userId\":%d,\"workoutId\":%d}".formatted(b.getId(), bWorkout.getId())))
            .andExpect(status().isForbidden());
    }

    @Test
    void cannotStartASessionFromSomeoneElsesWorkout() throws Exception {
        asA(jsonBody(post("/api/workout-sessions/start"),
            "{\"userId\":%d,\"workoutId\":%d}".formatted(a.getId(), bWorkout.getId())))
            .andExpect(status().isNotFound());
    }

    @Test
    void cannotAddTemplatesToSomeoneElsesRoutine() throws Exception {
        asA(jsonBody(post("/api/workout/add-to-routine"),
            "{\"userId\":%d,\"workoutId\":%d}".formatted(b.getId(), template.getId())))
            .andExpect(status().isForbidden());
        assertTrue(workouts.findByUserId(b.getId()).stream().noneMatch(w -> template.getId().equals(w.getPredefinedWorkoutId())));
    }

    // ------------------------------------ another user's record id -> 404

    @Test
    void cannotSeeOrChangeSomeoneElsesWorkout() throws Exception {
        asA(get("/api/workout/%d/details".formatted(bWorkout.getId()))).andExpect(status().isNotFound());
        asA(jsonBody(put("/api/workout/%d".formatted(bWorkout.getId())),
            "{\"name\":\"Hacked\",\"description\":\"x\",\"muscleGroups\":[\"BACK\"]}")).andExpect(status().isNotFound());
        asA(delete("/api/workout/%d".formatted(bWorkout.getId()))).andExpect(status().isNotFound());

        Workout after = workouts.findById(bWorkout.getId()).orElseThrow();
        assertEquals("Bob Push", after.getName());
    }

    @Test
    void cannotSeeOrChangeExercisesInSomeoneElsesWorkout() throws Exception {
        String base = "/api/workouts/%d/exercises".formatted(bWorkout.getId());
        asA(get(base)).andExpect(status().isNotFound());
        asA(jsonBody(post(base), "{\"exerciseId\":%d,\"targetSets\":3}".formatted(builtIn.getId())))
            .andExpect(status().isNotFound());
        asA(jsonBody(put(base + "/sync"), "{\"exerciseIds\":[%d]}".formatted(builtIn.getId())))
            .andExpect(status().isNotFound());
        asA(jsonBody(put(base + "/" + bWorkoutExercise.getId()), "{\"targetSets\":99}"))
            .andExpect(status().isNotFound());
        asA(delete(base + "/" + bWorkoutExercise.getId())).andExpect(status().isNotFound());

        WorkoutExercise after = workoutExercises.findById(bWorkoutExercise.getId()).orElseThrow();
        assertEquals(3, after.getTargetSets());
        assertEquals(1, workoutExercises.findByWorkoutIdOrderByOrderIndexAsc(bWorkout.getId()).size());
    }

    @Test
    void cannotTouchSomeoneElsesWorkoutSession() throws Exception {
        String base = "/api/workout-sessions/";
        asA(get(base + bSession.getId())).andExpect(status().isNotFound());
        asA(jsonBody(post(base + bSession.getId() + "/add-exercise"), "{\"exerciseId\":%d}".formatted(builtIn.getId())))
            .andExpect(status().isNotFound());
        asA(post(base + bSession.getId() + "/finish-workout")).andExpect(status().isNotFound());
        asA(delete(base + bSession.getId() + "/discard")).andExpect(status().isNotFound());
        asA(delete(base + bSession.getId() + "/history")).andExpect(status().isNotFound());

        asA(post(base + bSessionExercise.getId() + "/add-set")).andExpect(status().isNotFound());
        asA(jsonBody(put(base + "exercises/" + bSessionExercise.getId()), "{\"notes\":\"hacked\"}"))
            .andExpect(status().isNotFound());
        asA(delete(base + "exercises/" + bSessionExercise.getId())).andExpect(status().isNotFound());

        asA(jsonBody(put(base + bSet.getId() + "/update-set"), "{\"weight\":999,\"reps\":1,\"completed\":true}"))
            .andExpect(status().isNotFound());
        asA(delete(base + bSet.getId() + "/delete-set")).andExpect(status().isNotFound());

        // Everything of Bob's is still there and unchanged.
        assertTrue(entries.findById(bSession.getId()).isPresent());
        assertNotNull(entries.findById(bSession.getId()).orElseThrow().getUser());
        assertNull(entries.findById(bSession.getId()).orElseThrow().getCompletedAt());
        assertTrue(entryExercises.findById(bSessionExercise.getId()).isPresent());
        WorkoutEntrySet set = sets.findById(bSet.getId()).orElseThrow();
        assertEquals(60.0, set.getWeight());
        assertFalse(set.getCompleted());
    }

    private static void assertNull(Object o) {
        org.junit.jupiter.api.Assertions.assertNull(o);
    }

    @Test
    void missingIdsGiveTheSameAnswerAsSomeoneElsesIds() throws Exception {
        // So ids can't be probed to find out which records exist.
        asA(get("/api/workout/999999/details")).andExpect(status().isNotFound());
        asA(get("/api/workout-sessions/999999")).andExpect(status().isNotFound());
    }

    // ------------------------------- predefined templates: read-only for everyone

    @Test
    void predefinedWorkoutsCanBeReadButNotChanged() throws Exception {
        asA(get("/api/workout/predefined")).andExpect(status().isOk());
        asA(get("/api/workout/%d/details".formatted(template.getId()))).andExpect(status().isOk());
        asA(get("/api/workouts/%d/exercises".formatted(template.getId()))).andExpect(status().isOk());

        asA(jsonBody(put("/api/workout/%d".formatted(template.getId())),
            "{\"name\":\"Hacked\",\"muscleGroups\":[\"BACK\"]}")).andExpect(status().isNotFound());
        asA(delete("/api/workout/%d".formatted(template.getId()))).andExpect(status().isNotFound());
        asA(delete("/api/workouts/%d/exercises/%d".formatted(template.getId(), templateExercise.getId())))
            .andExpect(status().isNotFound());
        assertEquals("Starter Template", workouts.findById(template.getId()).orElseThrow().getName());
    }

    // ------------------------------------------------ normal use still works

    @Test
    void ownerCanUseTheirOwnWorkoutsAndSessions() throws Exception {
        asA(get("/api/workout/%d/details".formatted(aWorkout.getId()))).andExpect(status().isOk());

        asA(jsonBody(post("/api/workouts/%d/exercises".formatted(aWorkout.getId())),
            "{\"exerciseId\":%d,\"targetSets\":3,\"targetReps\":10,\"restSeconds\":60}".formatted(benchPress.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.exerciseName").value("Bench Press"));

        asA(jsonBody(put("/api/workout/%d".formatted(aWorkout.getId())),
            "{\"name\":\"Alice Pull\",\"description\":\"d\",\"muscleGroups\":[\"BACK\"]}"))
            .andExpect(status().isOk());

        asA(jsonBody(post("/api/workout-sessions/start"),
            "{\"userId\":%d,\"workoutId\":%d}".formatted(a.getId(), aWorkout.getId())))
            .andExpect(status().isOk());
        asA(get("/api/workout-sessions/user/%d/active".formatted(a.getId()))).andExpect(status().isOk());
    }

    @Test
    void anyoneCanStartASessionFromAPredefinedTemplate() throws Exception {
        asA(jsonBody(post("/api/workout-sessions/start"),
            "{\"userId\":%d,\"workoutId\":%d}".formatted(a.getId(), template.getId())))
            .andExpect(status().isOk());
    }

    @Test
    void ownerCanDeleteTheirOwnEmptyWorkout() throws Exception {
        asA(delete("/api/workout/%d".formatted(aWorkout.getId()))).andExpect(status().isNoContent());
        assertFalse(workouts.existsById(aWorkout.getId()));
    }

    // ------------------------------------------------------- workouts: creation

    @Test
    void newWorkoutsAlwaysBelongToTheCaller() throws Exception {
        // The client claims the workout belongs to Bob - the server must ignore that.
        asA(jsonBody(post("/api/workout/create"),
            "{\"user\":{\"id\":%d},\"name\":\"Sneaky\",\"muscleGroups\":[\"CHEST\"],\"isPredefined\":true}".formatted(b.getId())))
            .andExpect(status().isOk());

        Workout created = workouts.findByUserId(a.getId()).stream()
            .filter(w -> w.getName().equals("Sneaky")).findFirst().orElseThrow();
        assertEquals(a.getId(), created.getUser().getId());
        assertFalse(created.getIsPredefined());
        assertTrue(workouts.findByUserId(b.getId()).stream().noneMatch(w -> w.getName().equals("Sneaky")));
    }

    // ---------------------------------------------------------------- exercises

    @Test
    void exerciseListDoesNotLeakOtherUsersProfiles() throws Exception {
        asA(get("/api/exercise"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Bobs Secret Curl")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(b.getEmail()))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("createdBy"))));
    }

    @Test
    void cannotDeleteSomeoneElsesOrBuiltInExercises() throws Exception {
        asA(delete("/api/exercise/%d".formatted(bExercise.getId()))).andExpect(status().isForbidden());
        asA(delete("/api/exercise/%d".formatted(builtIn.getId()))).andExpect(status().isForbidden());
        assertTrue(exercises.existsById(bExercise.getId()));
        assertTrue(exercises.existsById(builtIn.getId()));
    }

    @Test
    void creatorCanDeleteTheirOwnUnusedExercise() throws Exception {
        mvc.perform(delete("/api/exercise/%d".formatted(bExercise.getId())).header("Authorization", bearer(b)))
            .andExpect(status().isNoContent());
        assertFalse(exercises.existsById(bExercise.getId()));
    }

    @Test
    void newExercisesAreOwnedByTheCallerAndCannotOverwriteExistingOnes() throws Exception {
        // The client passes an existing id: this must create a NEW exercise, not overwrite Bob's.
        asA(jsonBody(post("/api/exercise/add"),
            "{\"id\":%d,\"name\":\"Alice Fly\",\"primaryMuscleGroup\":\"CHEST\"}".formatted(bExercise.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Alice Fly"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("createdBy"))));

        assertEquals("Bobs Secret Curl", exercises.findById(bExercise.getId()).orElseThrow().getName());
        Exercise created = exercises.findAll().stream()
            .filter(e -> e.getName().equals("Alice Fly")).findFirst().orElseThrow();
        assertEquals(a.getId(), created.getCreatedBy().getId());
        assertTrue(!created.getId().equals(bExercise.getId()));
    }

    @Test
    void deletingAnExerciseThatIsInUseIsRefusedCleanly() throws Exception {
        // Bob's curl is used in Bob's workout: deleting it must be a clear 409, not a server error.
        addToWorkout(bWorkout, bExercise, 1);
        mvc.perform(delete("/api/exercise/%d".formatted(bExercise.getId())).header("Authorization", bearer(b)))
            .andExpect(status().isConflict());
    }
}
