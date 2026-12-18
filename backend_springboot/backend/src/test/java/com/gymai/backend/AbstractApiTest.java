package com.gymai.backend;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymai.backend.entity.Exercise;
import com.gymai.backend.entity.User;
import com.gymai.backend.entity.Workout;
import com.gymai.backend.entity.WorkoutEntry;
import com.gymai.backend.entity.WorkoutEntryExercise;
import com.gymai.backend.entity.WorkoutEntrySet;
import com.gymai.backend.entity.WorkoutExercise;
import com.gymai.backend.enums.Goal;
import com.gymai.backend.enums.MuscleGroup;
import com.gymai.backend.enums.SkillLevel;
import com.gymai.backend.repository.ExerciseRepository;
import com.gymai.backend.repository.UserRepository;
import com.gymai.backend.repository.WorkoutEntryExerciseRepository;
import com.gymai.backend.repository.WorkoutEntryRepository;
import com.gymai.backend.repository.WorkoutEntrySetRepository;
import com.gymai.backend.repository.WorkoutExerciseRepository;
import com.gymai.backend.repository.WorkoutRepository;
import com.gymai.backend.security.JwtUtils;

/**
 * Shared setup for API tests: real Spring context + real security filter chain + in-memory H2.
 * Every test runs in a transaction that is rolled back afterwards, so tests don't affect each other.
 * Requests are authenticated with real JWTs, exactly like the mobile/web app does it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
public abstract class AbstractApiTest {

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JwtUtils jwtUtils;

    @Autowired protected UserRepository users;
    @Autowired protected ExerciseRepository exercises;
    @Autowired protected WorkoutRepository workouts;
    @Autowired protected WorkoutExerciseRepository workoutExercises;
    @Autowired protected WorkoutEntryRepository entries;
    @Autowired protected WorkoutEntryExerciseRepository entryExercises;
    @Autowired protected WorkoutEntrySetRepository sets;

    private int counter = 0;

    protected User newUser(String name) {
        User u = new User();
        u.setFirstName(name);
        u.setLastName("Tester");
        u.setUserName(name.toLowerCase() + (++counter));
        u.setEmail(name.toLowerCase() + counter + "@example.com");
        u.setPasswordHash("not-a-real-hash-not-a-real-hash-not-a-real-hash-123456");
        u.setHeight(180);
        u.setWeight(80);
        u.setGoalWeight(75);
        u.setUserGoal(Goal.CUTTING);
        u.setSkillLevel(SkillLevel.BEGINNER);
        return users.save(u);
    }

    protected String bearer(User u) {
        return "Bearer " + jwtUtils.generateToken(u.getEmail());
    }

    protected Exercise newExercise(String name, User creator) {
        Exercise e = new Exercise();
        e.setName(name);
        e.setPrimaryMuscleGroup(MuscleGroup.CHEST);
        e.setCreatedBy(creator);
        return exercises.save(e);
    }

    protected Workout newWorkout(User owner, String name, boolean predefined) {
        Workout w = new Workout();
        w.setName(name);
        w.setUser(owner);
        w.setIsPredefined(predefined);
        w.setMuscleGroups(new ArrayList<>(List.of(MuscleGroup.CHEST)));
        return workouts.save(w);
    }

    protected WorkoutExercise addToWorkout(Workout w, Exercise e, int order) {
        WorkoutExercise we = new WorkoutExercise();
        we.setWorkout(w);
        we.setExercise(e);
        we.setOrderIndex(order);
        we.setTargetSets(3);
        we.setTargetReps(10);
        we.setRestSeconds(90);
        return workoutExercises.save(we);
    }

    /** An in-progress workout session (no completedAt) for the given user. */
    protected WorkoutEntry newSession(User owner, Workout w) {
        WorkoutEntry entry = new WorkoutEntry();
        entry.setUser(owner);
        entry.setWorkout(w);
        entry.setStartedAt(LocalDateTime.now().minusMinutes(5));
        return entries.save(entry);
    }

    protected WorkoutEntryExercise addToSession(WorkoutEntry entry, Exercise e) {
        WorkoutEntryExercise ex = new WorkoutEntryExercise();
        ex.setWorkoutEntry(entry);
        ex.setExercise(e);
        ex.setOrderIndex(0);
        ex.setTargetSets(3);
        ex.setTargetReps(10);
        return entryExercises.save(ex);
    }

    protected WorkoutEntrySet addSet(WorkoutEntryExercise ex, int index) {
        WorkoutEntrySet s = new WorkoutEntrySet();
        s.setWorkoutEntryExercise(ex);
        s.setSetIndex(index);
        s.setWeight(60.0);
        s.setReps(8);
        s.setCompleted(false);
        return sets.save(s);
    }
}
