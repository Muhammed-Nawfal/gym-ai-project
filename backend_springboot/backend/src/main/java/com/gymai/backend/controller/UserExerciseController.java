package com.gymai.backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.gymai.backend.dto.PreviousExercisePerformanceResponse;
import com.gymai.backend.entity.UserExercise;
import com.gymai.backend.security.AccessGuard;
import com.gymai.backend.service.UserExerciseService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/user-exercise")
@RequiredArgsConstructor
public class UserExerciseController {

    private final UserExerciseService userExerciseService;
    private final AccessGuard guard;

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<UserExercise>> getUserExercises(@PathVariable Long userId){
        guard.requireSelf(userId);
        List<UserExercise> userExercises = userExerciseService.getUserExercises(userId);
        return ResponseEntity.ok(userExercises);
    }

    @GetMapping("/user/{userId}/exercise/{exerciseId}/previous-performance")
    public ResponseEntity<PreviousExercisePerformanceResponse> getPreviousPerformance(@PathVariable Long userId, @PathVariable Long exerciseId){
        guard.requireSelf(userId);
        return ResponseEntity.ok(userExerciseService.getPreviousPerformance(userId, exerciseId));
    }
    
}
