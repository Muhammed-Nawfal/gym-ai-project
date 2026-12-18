package com.gymai.backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gymai.backend.dto.PersonalRecordDto;
import com.gymai.backend.dto.PersonalRecordHistoryDto;
import com.gymai.backend.dto.PersonalRecordStatsDto;
import com.gymai.backend.security.AccessGuard;
import com.gymai.backend.service.PersonalRecordService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/personal-records")
@RequiredArgsConstructor
public class PersonalRecordController {

    private final PersonalRecordService personalRecordService;
    private final AccessGuard guard;

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<PersonalRecordDto>> getPersonalRecords(@PathVariable Long userId) {
        guard.requireSelf(userId);
        return ResponseEntity.ok(personalRecordService.getPersonalRecordsForUser(userId));
    }

    @GetMapping("/user/{userId}/exercise/{exerciseId}/history")
    public ResponseEntity<List<PersonalRecordHistoryDto>> getPersonalRecordHistory(
        @PathVariable Long userId, @PathVariable Long exerciseId
    ) {
        guard.requireSelf(userId);
        return ResponseEntity.ok(personalRecordService.getHistoryForExercise(userId, exerciseId));
    }

    @GetMapping("/user/{userId}/stats")
    public ResponseEntity<PersonalRecordStatsDto> getStats(@PathVariable Long userId) {
        guard.requireSelf(userId);
        return ResponseEntity.ok(personalRecordService.getStatsForUser(userId));
    }
}