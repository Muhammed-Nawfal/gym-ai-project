import { Dumbbell, Trash2 } from "lucide-react-native";
import React, { useEffect, useState } from "react";
import { StyleSheet, Text, TouchableOpacity, View } from "react-native";
import type { WorkoutDetail, WorkoutExercise } from "../api/types";
import client from "../api/client";
import { useAuth } from "../context/AuthContext";
import DialogBoxModal from "./DialogBoxModal";
import { appColors, blackAlpha, goldAlpha, whiteAlpha } from "../constants/appColors";
import { showAlert } from "../utils/alert";

type WorkoutDetailModalProps = {
  workoutId: number;
  isOpen: boolean;
  onClose: () => void;
  onStartWorkout: (workoutId: number) => void;
  // May return a promise: the dialog waits for it, and shows an error if it throws.
  onAddToRoutine: (workoutId: number) => void | Promise<void>;
  onEditWorkout?: (workoutId: number) => void;
  onDelete: () => void;
  isPredefined: boolean;
};

const WorkoutDetailModal: React.FC<WorkoutDetailModalProps> = ({
  workoutId,
  isOpen,
  onClose,
  onStartWorkout,
  onAddToRoutine,
  isPredefined,
  onEditWorkout,
  onDelete,
}) => {
  const { token, user } = useAuth();
  const [workoutDetail, setWorkoutDetail] = useState<WorkoutDetail | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [adding, setAdding] = useState(false);

  useEffect(() => {
    if (!isOpen || !workoutId) return;

    setLoading(true);

    client
      .get(`/api/workout/${workoutId}/details`, { headers: { Authorization: `Bearer ${token}` } })
      .then((res) => setWorkoutDetail(res.data))
      .catch(() => setError("Failed to load workout details"))
      .finally(() => setLoading(false));
  }, [isOpen, workoutId, token]);

  if (!isOpen) return null;

  const canEdit = !!workoutDetail && workoutDetail.isPredefined === false && workoutDetail.userId === user?.id;

  const handleDeleteWorkout = async () => {
    setError(null);

    if (!canEdit) {
      setError("You can only delete your own workouts.");
      return;
    }

    try {
      await client.delete(`/api/workout/${workoutId}`, { headers: { Authorization: `Bearer ${token}` } });
      onClose();
      onDelete();
    } catch (err: any) {
      // The server explains why (e.g. the workout still has logged sessions).
      setError(err?.response?.data?.error ?? "Couldn't delete this workout. Please try again.");
    }
  };

  const handleAddToRoutine = async () => {
    // Ignore extra taps while the request is running (a sleeping server can take a while to answer),
    // otherwise the workout would be added more than once.
    if (adding) return;
    setError(null);
    setAdding(true);
    try {
      await onAddToRoutine(workoutId);
    } catch {
      setError("Couldn't add this workout. Please try again.");
    } finally {
      setAdding(false);
    }
  };

  const confirmDeleteWorkout = () => {
    showAlert(
      "Delete this workout?",
      "This removes the workout from your routine. This can't be undone.",
      [
        { text: "Cancel", style: "cancel" },
        { text: "Delete", style: "destructive", onPress: handleDeleteWorkout },
      ]
    );
  };

  return (
    <DialogBoxModal
      open={isOpen}
      onClose={onClose}
      title={workoutDetail ? workoutDetail.name : "Workout Details"}
      icon={<Dumbbell color={appColors.gold} />}
      headerActions={
        canEdit ? (
          <TouchableOpacity style={styles.deleteButton} onPress={confirmDeleteWorkout}>
            <Trash2 color={appColors.danger} size={16} />
          </TouchableOpacity>
        ) : undefined
      }
    >
      {error ? <Text style={styles.error}>{error}</Text> : null}
      {loading && <Text style={styles.muted}>Loading exercises...</Text>}

      {workoutDetail?.description && <Text style={[styles.muted, { marginBottom: 12 }]}>{workoutDetail.description}</Text>}

      {workoutDetail && (
        <View style={styles.statsRow}>
          <View style={styles.statBox}>
            <Text style={styles.statValue}>{workoutDetail.exercises.length}</Text>
            <Text style={styles.statLabel}>Exercises</Text>
          </View>
          <View style={styles.statBox}>
            <Text style={styles.statValue}>
              {workoutDetail.exercises.reduce((sum, ex) => sum + (ex.targetSets ?? 0), 0)}
            </Text>
            <Text style={styles.statLabel}>Total Sets</Text>
          </View>
        </View>
      )}

      {workoutDetail && (
        <View style={{ marginTop: 16, gap: 12 }}>
          <Text style={styles.sectionLabel}>Exercise Details</Text>

          {workoutDetail.exercises.map((ex: WorkoutExercise) => (
            <View key={ex.id} style={styles.exerciseCard}>
              <View style={styles.exerciseHeaderRow}>
                <Text style={styles.exerciseName}>{ex.exerciseName}</Text>
                {ex.primaryMuscleGroup ? (
                  <View style={styles.muscleBadge}>
                    <Text style={styles.muscleBadgeText}>{String(ex.primaryMuscleGroup)}</Text>
                  </View>
                ) : null}
              </View>

              <View style={styles.exerciseStatsRow}>
                <View style={styles.exerciseStatBox}>
                  <Text style={styles.exerciseStatLabel}>Sets</Text>
                  <Text style={styles.exerciseStatValue}>{ex.targetSets ?? "-"}</Text>
                </View>
                <View style={styles.exerciseStatBox}>
                  <Text style={styles.exerciseStatLabel}>Reps</Text>
                  <Text style={styles.exerciseStatValue}>{ex.targetReps ?? "-"}</Text>
                </View>
              </View>
            </View>
          ))}
        </View>
      )}

      <View style={styles.buttonRow}>
        {isPredefined && (
          <TouchableOpacity
            style={[styles.btnPrimary, adding && { opacity: 0.6 }]}
            onPress={handleAddToRoutine}
            disabled={adding}
          >
            <Text style={styles.btnPrimaryText}>{adding ? "Adding..." : "Add to My Workouts"}</Text>
          </TouchableOpacity>
        )}

        {!isPredefined && (
          <TouchableOpacity style={styles.btnPrimary} onPress={() => onStartWorkout(workoutId)}>
            <Text style={styles.btnPrimaryText}>Start Workout</Text>
          </TouchableOpacity>
        )}

        {canEdit && onEditWorkout && (
          <TouchableOpacity style={styles.btnSecondary} onPress={() => onEditWorkout(workoutId)}>
            <Text style={styles.btnSecondaryText}>Edit Workout</Text>
          </TouchableOpacity>
        )}

        <TouchableOpacity style={styles.btnDanger} onPress={onClose}>
          <Text style={styles.btnDangerText}>Close</Text>
        </TouchableOpacity>
      </View>

    </DialogBoxModal>
  );
};

const styles = StyleSheet.create({
  muted: {
    color: appColors.muted,
  },
  deleteButton: {
    width: 36,
    height: 36,
    borderRadius: 18,
    borderWidth: 1,
    borderColor: appColors.danger,
    alignItems: "center",
    justifyContent: "center",
  },
  statsRow: {
    flexDirection: "row",
    borderWidth: 1,
    borderColor: goldAlpha(0.3),
    borderRadius: 12,
    paddingVertical: 12,
  },
  statBox: {
    flex: 1,
    alignItems: "center",
  },
  statValue: {
    color: appColors.white,
    fontSize: 22,
    fontWeight: "600",
  },
  statLabel: {
    color: whiteAlpha(0.6),
    fontSize: 12,
    marginTop: 4,
  },
  sectionLabel: {
    color: appColors.muted,
    fontSize: 15,
  },
  exerciseCard: {
    borderWidth: 1,
    borderColor: goldAlpha(0.3),
    borderRadius: 14,
    padding: 16,
  },
  exerciseHeaderRow: {
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "center",
  },
  exerciseName: {
    color: appColors.white,
    fontSize: 16,
    fontWeight: "600",
    flex: 1,
  },
  muscleBadge: {
    borderWidth: 1,
    borderColor: goldAlpha(0.4),
    borderRadius: 999,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  muscleBadgeText: {
    color: appColors.gold,
    fontSize: 11,
    fontWeight: "500",
  },
  exerciseStatsRow: {
    flexDirection: "row",
    gap: 12,
    marginTop: 12,
  },
  exerciseStatBox: {
    flex: 1,
    backgroundColor: blackAlpha(0.4),
    borderRadius: 8,
    padding: 10,
  },
  exerciseStatLabel: {
    color: appColors.muted,
    fontSize: 11,
  },
  exerciseStatValue: {
    color: appColors.white,
    fontSize: 16,
    fontWeight: "600",
    marginTop: 4,
  },
  buttonRow: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: 10,
    marginTop: 20,
  },
  btnPrimary: {
    backgroundColor: appColors.gold,
    borderRadius: 6,
    paddingHorizontal: 16,
    paddingVertical: 10,
  },
  btnPrimaryText: {
    color: appColors.black,
    fontWeight: "600",
  },
  btnSecondary: {
    borderWidth: 1,
    borderColor: appColors.muted,
    borderRadius: 6,
    paddingHorizontal: 16,
    paddingVertical: 10,
  },
  btnSecondaryText: {
    color: appColors.ink,
    fontWeight: "600",
  },
  btnDanger: {
    borderWidth: 1,
    borderColor: appColors.danger,
    borderRadius: 6,
    paddingHorizontal: 16,
    paddingVertical: 10,
  },
  btnDangerText: {
    color: appColors.danger,
    fontWeight: "600",
  },
  error: {
    color: appColors.danger,
    marginBottom: 12,
  },
});

export default WorkoutDetailModal;
