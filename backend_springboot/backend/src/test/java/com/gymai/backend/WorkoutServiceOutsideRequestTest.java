package com.gymai.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.gymai.backend.dto.WorkoutDetailDto;
import com.gymai.backend.dto.WorkoutListDto;
import com.gymai.backend.entity.Exercise;
import com.gymai.backend.entity.User;
import com.gymai.backend.entity.Workout;
import com.gymai.backend.entity.WorkoutExercise;
import com.gymai.backend.enums.Goal;
import com.gymai.backend.enums.MuscleGroup;
import com.gymai.backend.enums.SkillLevel;
import com.gymai.backend.repository.ExerciseRepository;
import com.gymai.backend.repository.UserRepository;
import com.gymai.backend.repository.WorkoutExerciseRepository;
import com.gymai.backend.repository.WorkoutRepository;
import com.gymai.backend.service.WorkoutService;

/**
 * Jack's tools call the services from a background thread, with no web request and no open database session.
 * The other tests run inside one big transaction, which hides lazy-loading problems, so this one commits real
 * data and then reads it back with no transaction around the call.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
class WorkoutServiceOutsideRequestTest {

    @Autowired WorkoutService workoutService;
    @Autowired PlatformTransactionManager txManager;
    @Autowired UserRepository users;
    @Autowired ExerciseRepository exercises;
    @Autowired WorkoutRepository workouts;
    @Autowired WorkoutExerciseRepository workoutExercises;

    Long userId;
    Long workoutId;

    @AfterEach
    void cleanUp() {
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            if (workoutId != null) workouts.deleteById(workoutId);
            if (userId != null) users.deleteById(userId);
        });
    }

    @Test
    void workoutDetailCanBeReadWithoutAnOpenSession() {
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            User u = new User();
            u.setFirstName("Agent");
            u.setLastName("Tester");
            u.setUserName("agenttester");
            u.setEmail("agenttester@example.com");
            u.setPasswordHash("not-a-real-hash-not-a-real-hash-not-a-real-hash-123456");
            u.setHeight(180);
            u.setWeight(80);
            u.setGoalWeight(75);
            u.setUserGoal(Goal.CUTTING);
            u.setSkillLevel(SkillLevel.BEGINNER);
            u = users.save(u);
            userId = u.getId();

            Exercise bench = new Exercise();
            bench.setName("Agent Bench");
            bench.setPrimaryMuscleGroup(MuscleGroup.CHEST);
            bench = exercises.save(bench);

            Workout w = new Workout();
            w.setName("Agent Push");
            w.setUser(u);
            w.setIsPredefined(false);
            w.setMuscleGroups(new ArrayList<>(List.of(MuscleGroup.CHEST)));
            w = workouts.save(w);
            workoutId = w.getId();

            WorkoutExercise we = new WorkoutExercise();
            we.setWorkout(w);
            we.setExercise(bench);
            we.setOrderIndex(0);
            we.setTargetSets(3);
            we.setTargetReps(10);
            we.setRestSeconds(90);
            workoutExercises.save(we);
        });

        // Same two calls GymAgentService.getWorkoutSplit makes, with no surrounding transaction.
        List<WorkoutListDto> list = workoutService.getUserWorkouts(userId);
        assertEquals(1, list.size());

        WorkoutDetailDto detail = workoutService.getWorkoutDetail(list.get(0).id());
        assertEquals(1, detail.exercises().size());
        assertEquals("Agent Bench", detail.exercises().get(0).exerciseName());
    }
}
