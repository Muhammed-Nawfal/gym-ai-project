package com.gymai.backend.service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import com.gymai.backend.entity.Exercise;

/**
 * Finds the library exercise a workout plan means by a name such as "Barbell Back Squat".
 *
 * Only names that really are the same exercise match. The earlier fuzzy (trigram) lookup treated names that merely
 * share a word as similar, and turned "Barbell Back Squat" into "Barbell Row". When nothing matches, the caller
 * creates a new exercise instead, which is far better than saving the wrong one.
 */
public final class ExerciseNameMatcher {

    private ExerciseNameMatcher() {}

    /** Lower case, without anything in brackets or punctuation: "Romanian Deadlift (RDL)!" -> "romanian deadlift". */
    static String normalize(String name) {
        if (name == null) return "";
        return name.toLowerCase()
            .replaceAll("\\([^)]*\\)", " ")
            .replaceAll("[^a-z0-9]+", " ")
            .trim();
    }

    /** Drops wording that doesn't change which exercise it is: "barbell back squat" -> "squat", "barbell row" -> "row". */
    static String simplify(String normalized) {
        return (" " + normalized + " ")
            .replace(" back squat ", " squat ")
            .replace(" barbell ", " ")
            .trim()
            .replaceAll("\\s+", " ");
    }

    public static Optional<Exercise> find(String proposedName, List<Exercise> library, Long userId) {
        String wanted = normalize(proposedName);
        if (wanted.isEmpty()) return Optional.empty();

        // 1. The same name. 2. The same name once filler words are removed on both sides.
        Optional<Exercise> exact = best(library, userId, e -> normalize(e.getName()).equals(wanted));
        if (exact.isPresent()) return exact;

        String simplified = simplify(wanted);
        return best(library, userId, e -> simplify(normalize(e.getName())).equals(simplified));
    }

    /** If several exercises qualify, prefer the built-in one, then the user's own, then the oldest. */
    private static Optional<Exercise> best(List<Exercise> library, Long userId, Predicate<Exercise> matches) {
        return library.stream()
            .filter(matches)
            .min(Comparator
                .comparingInt((Exercise e) -> e.getCreatedBy() == null ? 0
                    : e.getCreatedBy().getId().equals(userId) ? 1 : 2)
                .thenComparing(Exercise::getId));
    }
}
