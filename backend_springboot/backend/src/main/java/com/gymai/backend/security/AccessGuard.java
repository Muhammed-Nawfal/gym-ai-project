package com.gymai.backend.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.gymai.backend.entity.User;
import com.gymai.backend.entity.Workout;
import com.gymai.backend.entity.WorkoutEntry;
import com.gymai.backend.entity.WorkoutEntryExercise;
import com.gymai.backend.entity.WorkoutEntrySet;
import com.gymai.backend.entity.WorkoutExercise;
import com.gymai.backend.repository.UserRepository;
import com.gymai.backend.repository.WorkoutEntryExerciseRepository;
import com.gymai.backend.repository.WorkoutEntryRepository;
import com.gymai.backend.repository.WorkoutEntrySetRepository;
import com.gymai.backend.repository.WorkoutExerciseRepository;
import com.gymai.backend.repository.WorkoutRepository;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;

/**
 * Central place for "does this logged-in user own this thing?" checks.
 *
 * Controllers call these before touching data so a user can never read or
 * change someone else's records just by guessing an id in the URL.
 *
 * - A {@code userId} that isn't the caller's own  -> 403 (AccessDeniedException)
 * - A record id that is missing OR belongs to someone else -> 404
 *   (same response for both, so ids can't be probed to see what exists)
 */
@Component
@RequiredArgsConstructor
public class AccessGuard {

    private final UserRepository userRepository;
    private final WorkoutRepository workoutRepository;
    private final WorkoutExerciseRepository workoutExerciseRepository;
    private final WorkoutEntryRepository workoutEntryRepository;
    private final WorkoutEntryExerciseRepository workoutEntryExerciseRepository;
    private final WorkoutEntrySetRepository workoutEntrySetRepository;

    /** The user making the current request, resolved from the JWT. */
    public User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new AccessDeniedException("Not authenticated");
        }
        return userRepository.findByEmail(auth.getName())
            .orElseThrow(() -> new AccessDeniedException("User not found"));
    }

    public Long currentUserId() {
        return currentUser().getId();
    }

    /** The {@code userId} in a URL or request body must be the caller's own id. */
    public void requireSelf(Long userId) {
        if (userId == null || !userId.equals(currentUserId())) {
            throw new AccessDeniedException("You can only access your own data");
        }
    }

    /** A workout the caller may view: their own, or a predefined template. */
    public Workout requireReadableWorkout(Long workoutId) {
        Workout workout = workoutRepository.findById(workoutId)
            .orElseThrow(() -> new EntityNotFoundException("Workout not found"));
        boolean predefined = Boolean.TRUE.equals(workout.getIsPredefined());
        if (!predefined && !isOwner(workout.getUser())) {
            throw new EntityNotFoundException("Workout not found");
        }
        return workout;
    }

    /** A workout the caller may change or delete: their own, never a predefined template. */
    public Workout requireEditableWorkout(Long workoutId) {
        Workout workout = workoutRepository.findById(workoutId)
            .orElseThrow(() -> new EntityNotFoundException("Workout not found"));
        if (Boolean.TRUE.equals(workout.getIsPredefined()) || !isOwner(workout.getUser())) {
            throw new EntityNotFoundException("Workout not found");
        }
        return workout;
    }

    /** A row inside one of the caller's own workouts. */
    public WorkoutExercise requireEditableWorkoutExercise(Long workoutExerciseId) {
        WorkoutExercise we = workoutExerciseRepository.findById(workoutExerciseId)
            .orElseThrow(() -> new EntityNotFoundException("Exercise not found"));
        Workout workout = we.getWorkout();
        if (workout == null || Boolean.TRUE.equals(workout.getIsPredefined()) || !isOwner(workout.getUser())) {
            throw new EntityNotFoundException("Exercise not found");
        }
        return we;
    }

    public WorkoutEntry requireOwnedWorkoutEntry(Long workoutEntryId) {
        WorkoutEntry entry = workoutEntryRepository.findById(workoutEntryId)
            .orElseThrow(() -> new EntityNotFoundException("Workout session not found"));
        if (!isOwner(entry.getUser())) {
            throw new EntityNotFoundException("Workout session not found");
        }
        return entry;
    }

    public WorkoutEntryExercise requireOwnedWorkoutEntryExercise(Long workoutEntryExerciseId) {
        WorkoutEntryExercise ex = workoutEntryExerciseRepository.findById(workoutEntryExerciseId)
            .orElseThrow(() -> new EntityNotFoundException("Exercise not found in session"));
        if (ex.getWorkoutEntry() == null || !isOwner(ex.getWorkoutEntry().getUser())) {
            throw new EntityNotFoundException("Exercise not found in session");
        }
        return ex;
    }

    public WorkoutEntrySet requireOwnedWorkoutEntrySet(Long setId) {
        WorkoutEntrySet set = workoutEntrySetRepository.findById(setId)
            .orElseThrow(() -> new EntityNotFoundException("Set not found"));
        WorkoutEntryExercise ex = set.getWorkoutEntryExercise();
        if (ex == null || ex.getWorkoutEntry() == null || !isOwner(ex.getWorkoutEntry().getUser())) {
            throw new EntityNotFoundException("Set not found");
        }
        return set;
    }

    private boolean isOwner(User owner) {
        return owner != null && owner.getId().equals(currentUserId());
    }
}
