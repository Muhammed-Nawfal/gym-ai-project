package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;
import com.gymai.backend.entity.Exercise;
import com.gymai.backend.entity.User;
import com.gymai.backend.service.ExerciseNameMatcher;

/**
 * "Apply to my workouts" turns the exercise names Jack proposes into library exercises. A loose similarity match
 * once turned "Barbell Back Squat" into "Barbell Row", so these pin down what is, and is not, treated as the same.
 */
class ApplyPlanExerciseMatchingTest extends AbstractApiTest {

    @Autowired jakarta.persistence.EntityManager em;

    private static Exercise ex(long id, String name, User creator) {
        Exercise e = new Exercise();
        e.setId(id);
        e.setName(name);
        e.setCreatedBy(creator);
        return e;
    }

    private static String match(String proposed, List<Exercise> library) {
        return ExerciseNameMatcher.find(proposed, library, 1L).map(Exercise::getName).orElse(null);
    }

    @Test
    void matcherOnlyTreatsRealNamesAsTheSameExercise() {
        List<Exercise> library = List.of(
            ex(1, "Squat", null), ex(2, "Barbell Row", null), ex(3, "Romanian Deadlift", null),
            ex(4, "Bench Press", null), ex(5, "Leg Curl", null), ex(6, "Incline DB Press", null));

        assertEquals("Squat", match("Barbell Back Squat", library));       // the reported bug
        assertEquals("Squat", match("Back Squat", library));
        assertEquals("Squat", match("squat", library));
        assertEquals("Barbell Row", match("Barbell Row", library));         // exact beats simplified
        assertEquals("Romanian Deadlift", match("Romanian Deadlift (RDL)", library));
        assertEquals("Bench Press", match("Barbell Bench Press", library));
        assertEquals("Leg Curl", match("leg  curl!", library));

        // Different exercises that merely share words must NOT match: the caller creates them instead.
        assertEquals(null, match("Lying Leg Curl", library));
        assertEquals(null, match("Incline Dumbbell Bench Press", library));
        assertEquals(null, match("Front Squat", library));
        assertEquals(null, match("Barbell Curl", library));
        assertEquals(null, match("", library));
        assertEquals(Optional.empty(), ExerciseNameMatcher.find(null, library, 1L));
    }

    @Test
    void builtInExerciseWinsOverSomeoneElsesCopyOfTheSameName() {
        User other = new User();
        other.setId(99L);
        List<Exercise> library = List.of(ex(10, "Squat", other), ex(11, "Squat", null));
        assertEquals(11L, ExerciseNameMatcher.find("Squat", library, 1L).get().getId());

        User me = new User();
        me.setId(1L);
        List<Exercise> mine = List.of(ex(10, "Hanging Leg Raise", other), ex(12, "Hanging Leg Raise", me));
        assertEquals(12L, ExerciseNameMatcher.find("Hanging Leg Raise", mine, 1L).get().getId());
    }

    @Test
    void applyingAPlanSavesTheRightExercisesAndCreatesMissingOnes() throws Exception {
        User user = newUser("Planner");
        newExercise("Squat", null);
        newExercise("Barbell Row", null);

        String body = """
            {"workoutName":"Leg Workout","exercises":[
              {"exerciseName":"Barbell Back Squat","sets":3,"targetReps":8,"restSeconds":180,"primaryMuscleGroup":"LEG"},
              {"exerciseName":"Lying Leg Curl","sets":3,"targetReps":12,"restSeconds":90,"primaryMuscleGroup":"LEG"},
              {"exerciseName":"Cable Pallof Press","sets":3,"targetReps":15,"restSeconds":90,"primaryMuscleGroup":"CORE"}]}
            """;
        String response = mvc.perform(post("/api/workout/apply-plan")
                .header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        long workoutId = json.readTree(response).get("workout").get("id").asLong();
        em.flush();
        em.clear();
        String details = mvc.perform(get("/api/workout/" + workoutId + "/details").header("Authorization", bearer(user)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        JsonNode exercises = json.readTree(details).get("exercises");
        assertEquals(3, exercises.size());
        assertEquals("Squat", exercises.get(0).get("exerciseName").asText());   // not Barbell Row
        assertEquals("Lying Leg Curl", exercises.get(1).get("exerciseName").asText());
        assertEquals("Cable Pallof Press", exercises.get(2).get("exerciseName").asText());
        assertTrue(json.readTree(response).get("skippedExercises").isEmpty());
    }

    @Test
    void forearmsCanBeUsedAsAMuscleGroup() throws Exception {
        User user = newUser("Gripper");
        String body = """
            {"workoutName":"Grip Day","exercises":[
              {"exerciseName":"Wrist Curl","sets":3,"targetReps":15,"restSeconds":60,
               "primaryMuscleGroup":"FOREARMS","secondaryMuscleGroup":"BICEP"}]}
            """;
        String response = mvc.perform(post("/api/workout/apply-plan")
                .header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        long workoutId = json.readTree(response).get("workout").get("id").asLong();
        em.flush();
        em.clear();
        String details = mvc.perform(get("/api/workout/" + workoutId + "/details").header("Authorization", bearer(user)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals("FOREARMS", json.readTree(details).get("exercises").get(0).get("primaryMuscleGroup").asText());
    }
}
