package com.gymai.backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.gymai.backend.entity.Exercise;
import com.gymai.backend.security.AccessGuard;
import com.gymai.backend.service.ExerciseService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/exercise")
@RequiredArgsConstructor
public class ExerciseController {

    private final ExerciseService exerciseService;
    private final AccessGuard guard;

    @PostMapping("/add")
    public ResponseEntity<Exercise> add(@RequestBody Exercise ex){
        // Always a brand-new exercise owned by the caller: ignore any id/creator the client sent
        // (an id would make save() overwrite someone else's exercise).
        ex.setId(null);
        ex.setCreatedBy(guard.currentUser());
        Exercise savedExercise = exerciseService.addExercise(ex);
        return ResponseEntity.ok(savedExercise);
    }

    @GetMapping
    public ResponseEntity<List<Exercise>> getAllExercises(){
        return ResponseEntity.ok(exerciseService.getAllExercise());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Exercise> getExerciseById(@PathVariable Long id){
        return ResponseEntity.ok(exerciseService.getExerciseByID(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteExerciseById(@PathVariable Long id){
        exerciseService.deleteExercise(id, guard.currentUserId());
        return ResponseEntity.noContent().build();
    }

    
}
