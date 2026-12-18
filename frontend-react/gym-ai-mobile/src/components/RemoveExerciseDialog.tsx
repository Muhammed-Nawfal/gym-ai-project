import { Trash2 } from "lucide-react-native";
import React from "react";
import { StyleSheet, Text, TouchableOpacity, View } from "react-native";
import { appColors, dangerAlpha, goldAlpha } from "../constants/appColors";
import DialogBoxModal from "./DialogBoxModal";

type RemoveExerciseDialogProps = {
  open: boolean;
  exerciseName: string;
  /** Name of the saved workout this session came from, shown on the second option. */
  workoutName?: string;
  /** True while a request is running: the buttons are disabled so nothing is sent twice. */
  busy?: boolean;
  onRemoveFromSession: () => void;
  onRemoveFromWorkout: () => void;
  onClose: () => void;
};

/**
 * Asks how an exercise should be removed while working out. It is a real dialog rather than the system
 * alert because the browser's confirm() box only has OK/Cancel, and we need three choices.
 */
export default function RemoveExerciseDialog({
  open,
  exerciseName,
  workoutName,
  busy = false,
  onRemoveFromSession,
  onRemoveFromWorkout,
  onClose,
}: RemoveExerciseDialogProps) {
  return (
    <DialogBoxModal
      open={open}
      onClose={busy ? () => {} : onClose}
      title={`Remove ${exerciseName}?`}
      icon={<Trash2 color={appColors.danger} size={20} />}
    >
      <Text style={styles.intro}>How do you want to remove it?</Text>

      <TouchableOpacity
        style={[styles.option, styles.optionSession, busy && styles.disabled]}
        onPress={onRemoveFromSession}
        disabled={busy}
        accessibilityRole="button"
      >
        <Text style={styles.optionTitle}>This session only</Text>
        <Text style={styles.optionHint}>It stays in your saved workout, so it will be back next time.</Text>
      </TouchableOpacity>

      <TouchableOpacity
        style={[styles.option, styles.optionWorkout, busy && styles.disabled]}
        onPress={onRemoveFromWorkout}
        disabled={busy}
        accessibilityRole="button"
      >
        <Text style={[styles.optionTitle, styles.optionTitleDanger]}>
          {workoutName ? `Remove from ${workoutName} too` : "Remove from my saved workout too"}
        </Text>
        <Text style={styles.optionHint}>Gone from this session and from the saved workout for good.</Text>
      </TouchableOpacity>

      <View style={styles.cancelRow}>
        <TouchableOpacity onPress={onClose} disabled={busy} accessibilityRole="button" style={busy && styles.disabled}>
          <Text style={styles.cancelText}>Cancel</Text>
        </TouchableOpacity>
      </View>
    </DialogBoxModal>
  );
}

const styles = StyleSheet.create({
  intro: {
    color: appColors.muted,
    marginBottom: 14,
  },
  option: {
    borderRadius: 10,
    borderWidth: 1,
    paddingHorizontal: 16,
    paddingVertical: 12,
    marginBottom: 10,
    gap: 4,
  },
  optionSession: {
    borderColor: goldAlpha(0.45),
    backgroundColor: goldAlpha(0.06),
  },
  optionWorkout: {
    borderColor: dangerAlpha(0.5),
    backgroundColor: dangerAlpha(0.06),
  },
  optionTitle: {
    color: appColors.gold,
    fontWeight: "700",
    fontSize: 15,
  },
  optionTitleDanger: {
    color: appColors.danger,
  },
  optionHint: {
    color: appColors.muted,
    fontSize: 13,
  },
  cancelRow: {
    alignItems: "center",
    marginTop: 6,
  },
  cancelText: {
    color: appColors.ink,
    fontWeight: "600",
    paddingVertical: 8,
    paddingHorizontal: 16,
  },
  disabled: {
    opacity: 0.5,
  },
});
