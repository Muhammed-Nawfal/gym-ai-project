package com.gymai.backend.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import com.gymai.backend.entity.Exercise;
import com.gymai.backend.repository.ExerciseRepository;
import com.gymai.backend.repository.PersonalRecordRepository;
import com.gymai.backend.repository.UserExerciseRepository;
import com.gymai.backend.repository.WorkoutEntryExerciseRepository;
import com.gymai.backend.repository.WorkoutExerciseRepository;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExerciseService {

    private final ExerciseRepository exerciseRepository;
    private final WorkoutExerciseRepository workoutExerciseRepository;
    private final WorkoutEntryExerciseRepository workoutEntryExerciseRepository;
    private final PersonalRecordRepository personalRecordRepository;
    private final UserExerciseRepository userExerciseRepository;

    public Exercise addExercise(Exercise exercise){
        validateGroups(exercise);
        return exerciseRepository.save(exercise);
    }

    public List<Exercise> getAllExercise(){
        return exerciseRepository.findAll();
    }

    public Exercise getExerciseByID(Long id){
        return exerciseRepository.findById(id).orElseThrow(()-> new EntityNotFoundException("Exercise not found with id: " + id));
    }

    /** Only the user who created a custom exercise may delete it; built-in exercises can't be deleted. */
    public void deleteExercise(Long id, Long requestingUserId){
        Exercise exercise = exerciseRepository.findById(id)
            .orElseThrow(() -> new EntityNotFoundException("Exercise not found with id: " + id));
        if (exercise.getCreatedBy() == null || !exercise.getCreatedBy().getId().equals(requestingUserId)) {
            throw new AccessDeniedException("You can only delete exercises you created");
        }
        if (workoutExerciseRepository.existsByExerciseId(id)
                || workoutEntryExerciseRepository.existsByExerciseId(id)
                || personalRecordRepository.existsByExerciseId(id)
                || userExerciseRepository.existsByExerciseId(id)) {
            throw new IllegalStateException("This exercise is used in workouts and can't be deleted");
        }
        try {
            exerciseRepository.delete(exercise);
            exerciseRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException("This exercise is used in workouts and can't be deleted");
        }
    }

    private void validateGroups(Exercise e) {
        if (e.getPrimaryMuscleGroup() == null)
            throw new IllegalArgumentException("Primary muscle group is required");

        if (e.getSecondaryMuscleGroup() != null && e.getSecondaryMuscleGroup() == e.getPrimaryMuscleGroup())
            throw new IllegalArgumentException("Secondary cannot equal primary");

        if (e.getTertiaryMuscleGroup() != null &&
            (e.getTertiaryMuscleGroup() == e.getPrimaryMuscleGroup() ||
            (e.getSecondaryMuscleGroup() != null && e.getTertiaryMuscleGroup() == e.getSecondaryMuscleGroup())))
            throw new IllegalArgumentException("Tertiary must be different");
    }
    
}
