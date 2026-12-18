package com.gymai.backend.controller;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.gymai.backend.dto.AddWorkoutToRoutineRequest;
import com.gymai.backend.dto.ApplyWorkoutPlanRequest;
import com.gymai.backend.dto.ApplyWorkoutPlanResponse;
import com.gymai.backend.dto.ProposedExerciseDto;
import com.gymai.backend.dto.UpdateWorkoutRequest;
import com.gymai.backend.dto.WorkoutDetailDto;
import com.gymai.backend.dto.WorkoutListDto;
import com.gymai.backend.entity.Exercise;
import com.gymai.backend.entity.User;
import com.gymai.backend.entity.Workout;
import com.gymai.backend.entity.WorkoutExercise;
import com.gymai.backend.repository.ExerciseRepository;
import com.gymai.backend.repository.UserRepository;
import com.gymai.backend.security.AccessGuard;
import com.gymai.backend.service.ExerciseNameMatcher;
import com.gymai.backend.service.WorkoutService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/workout")
@RequiredArgsConstructor
public class WorkoutController {

    private final WorkoutService workoutService;
    private final ExerciseRepository exerciseRepository;
    private final UserRepository userRepository;
    private final AccessGuard guard;

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<WorkoutListDto>> getUserWorkouts(@PathVariable Long userId){
        guard.requireSelf(userId);
        return ResponseEntity.ok(workoutService.getUserWorkouts(userId));
    }

    @GetMapping("/predefined")
    public ResponseEntity<List<WorkoutListDto>> getPredefinedWorkouts(){
        return ResponseEntity.ok(workoutService.getPredefinedWorkouts());
    }

    @PostMapping("/create")
    public ResponseEntity<Workout> createUserWorkout(@RequestBody Workout workout){
        // Never trust the client for ownership or ids: the workout always belongs to the caller
        // and starts empty (exercises are added through the workout-exercises endpoints).
        workout.setId(null);
        workout.setUser(guard.currentUser());
        workout.setWorkoutExercises(new ArrayList<>());
        return ResponseEntity.ok(workoutService.createUserWorkout(workout));
    }

    @DeleteMapping("/{workoutId}")
    public ResponseEntity<Void> deleteWorkout(@PathVariable Long workoutId) {
        guard.requireEditableWorkout(workoutId);
        workoutService.deleteWorkout(workoutId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{workoutId}/details")
    public ResponseEntity<WorkoutDetailDto> getWorkoutDetail(@PathVariable Long workoutId) {
        guard.requireReadableWorkout(workoutId);
        return ResponseEntity.ok(workoutService.getWorkoutDetail(workoutId));
    }

    @PostMapping("/add-to-routine")
    public ResponseEntity<WorkoutListDto> addToRoutine(@RequestBody AddWorkoutToRoutineRequest req) {
        guard.requireSelf(req.getUserId());
        return ResponseEntity.ok(workoutService.addTemplateToUserRoutine(req));
    }

    @PutMapping("/{workoutId}")
    public ResponseEntity<WorkoutDetailDto> updateWorkout(
        @PathVariable Long workoutId,
        @RequestBody UpdateWorkoutRequest req,
        Authentication auth
    ) {
        guard.requireEditableWorkout(workoutId);
        return ResponseEntity.ok(workoutService.updateWorkout(workoutId, req, auth));
    }

    @PostMapping("/apply-plan")
    public ResponseEntity<ApplyWorkoutPlanResponse> applyWorkoutPlan(@RequestBody ApplyWorkoutPlanRequest request, Authentication auth) {
        List<WorkoutExercise> workoutExercises = new ArrayList<>();
        List<String> skippedExercises = new ArrayList<>();
        int orderIndex = 0;
        User me = userRepository.findByEmail(auth.getName()).orElse(null);
        List<Exercise> library = new ArrayList<>(exerciseRepository.findAll());
        for (ProposedExerciseDto proposed : request.exercises()) {
            Exercise exercise = ExerciseNameMatcher.find(proposed.getExerciseName(), library, me == null ? null : me.getId())
                    .orElse(null);

            if (exercise == null) {
                if (proposed.getPrimaryMuscleGroup() == null) {
                    // Can't create an exercise without its required primary muscle group -
                    // this should be rare since the agent is instructed to always provide one.
                    skippedExercises.add(proposed.getExerciseName());
                    continue;
                }

                Exercise newExercise = new Exercise();
                newExercise.setName(proposed.getExerciseName());
                newExercise.setPrimaryMuscleGroup(proposed.getPrimaryMuscleGroup());
                newExercise.setSecondaryMuscleGroup(proposed.getSecondaryMuscleGroup());
                newExercise.setCreatedBy(me);
                exercise = exerciseRepository.save(newExercise);
                library.add(exercise); // a later exercise with the same name in this plan reuses it
            }

            WorkoutExercise we = new WorkoutExercise();
            we.setExercise(exercise);
            we.setOrderIndex(orderIndex++);
            we.setTargetSets(proposed.getSets());
            we.setTargetReps(proposed.getTargetReps());
            we.setRestSeconds(proposed.getRestSeconds());
            workoutExercises.add(we);
        }

        Workout saved = workoutService.applyWorkoutPlan(request.workoutId(), request.workoutName(), workoutExercises, auth);
        return ResponseEntity.ok(new ApplyWorkoutPlanResponse(saved, skippedExercises));
    }

}
