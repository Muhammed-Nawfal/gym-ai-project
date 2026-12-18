import { CloudOff } from "lucide-react-native";
import React from "react";
import { StyleSheet, Text, TouchableOpacity, View } from "react-native";
import { appColors, goldAlpha } from "../constants/appColors";

type ErrorStateProps = {
  title?: string;
  message?: string;
  onRetry?: () => void;
  /** true = fills the whole screen (default). false = compact block to drop inside a section. */
  fullScreen?: boolean;
};

/** Friendly "something went wrong" block with a retry button. Pairs with LoadingScreen. */
export default function ErrorState({
  title = "Couldn't load this",
  message = "Check your connection and try again.",
  onRetry,
  fullScreen = true,
}: ErrorStateProps) {
  return (
    <View style={[styles.container, fullScreen ? styles.fullScreen : styles.compact]}>
      <View style={styles.iconCircle}>
        <CloudOff color={appColors.gold} size={28} />
      </View>
      <Text style={styles.title}>{title}</Text>
      <Text style={styles.message}>{message}</Text>
      {onRetry ? (
        <TouchableOpacity style={styles.button} onPress={onRetry} accessibilityRole="button">
          <Text style={styles.buttonText}>Try again</Text>
        </TouchableOpacity>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    alignItems: "center",
    justifyContent: "center",
    gap: 10,
    paddingHorizontal: 32,
  },
  fullScreen: {
    flex: 1,
    backgroundColor: appColors.black,
  },
  compact: {
    paddingVertical: 32,
  },
  iconCircle: {
    width: 64,
    height: 64,
    borderRadius: 32,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: goldAlpha(0.12),
    borderWidth: 1,
    borderColor: goldAlpha(0.25),
    marginBottom: 6,
  },
  title: {
    color: appColors.white,
    fontSize: 18,
    fontWeight: "600",
    textAlign: "center",
  },
  message: {
    color: appColors.muted,
    fontSize: 14,
    textAlign: "center",
    maxWidth: 280,
  },
  button: {
    marginTop: 10,
    backgroundColor: appColors.gold,
    paddingHorizontal: 28,
    paddingVertical: 12,
    borderRadius: 10,
  },
  buttonText: {
    color: appColors.black,
    fontWeight: "700",
    fontSize: 15,
  },
});
