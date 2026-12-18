import React, { useEffect, useState } from "react";
import { Animated, Easing, Platform, StyleSheet, Text, View } from "react-native";
import { appColors, goldAlpha } from "../constants/appColors";

type LoadingScreenProps = {
  /** Small caption under the logo. */
  message?: string;
  /** true = fills the whole screen (default). false = compact block to drop inside a section. */
  fullScreen?: boolean;
};

// The native driver isn't available for these animations on web.
const useNativeDriver = Platform.OS !== "web";

const BAR_WIDTH = 140;
const BAR_SEGMENT = 48;

/**
 * App-wide loading state: the JackZilla mark with a soft pulsing gold glow,
 * and a thin shimmer bar underneath. Use it for any "waiting for data" screen.
 */
export default function LoadingScreen({ message = "Loading", fullScreen = true }: LoadingScreenProps) {
  const [pulse] = useState(() => new Animated.Value(0));
  const [shimmer] = useState(() => new Animated.Value(0));

  useEffect(() => {
    const pulseLoop = Animated.loop(
      Animated.timing(pulse, {
        toValue: 1,
        duration: 1600,
        easing: Easing.out(Easing.quad),
        useNativeDriver,
      })
    );
    const shimmerLoop = Animated.loop(
      Animated.timing(shimmer, {
        toValue: 1,
        duration: 1200,
        easing: Easing.inOut(Easing.quad),
        useNativeDriver,
      })
    );
    pulseLoop.start();
    shimmerLoop.start();
    return () => {
      pulseLoop.stop();
      shimmerLoop.stop();
    };
  }, [pulse, shimmer]);

  const size = fullScreen ? 96 : 64;
  const ringSize = size + 28;

  // Ring expands outward while fading, then restarts - reads as a heartbeat.
  const ringScale = pulse.interpolate({ inputRange: [0, 1], outputRange: [0.85, 1.6] });
  const ringOpacity = pulse.interpolate({ inputRange: [0, 0.2, 1], outputRange: [0, 0.55, 0] });
  // The logo itself breathes slightly.
  const logoScale = pulse.interpolate({ inputRange: [0, 0.35, 1], outputRange: [1, 1.05, 1] });
  const barX = shimmer.interpolate({ inputRange: [0, 1], outputRange: [-BAR_SEGMENT, BAR_WIDTH] });

  return (
    <View
      style={[styles.container, fullScreen ? styles.fullScreen : styles.compact]}
      accessibilityRole="progressbar"
      accessibilityLabel={message}
    >
      <View style={[styles.logoWrap, { width: ringSize, height: ringSize }]}>
        <Animated.View
          style={[
            styles.ring,
            {
              width: ringSize,
              height: ringSize,
              borderRadius: ringSize / 2,
              opacity: ringOpacity,
              transform: [{ scale: ringScale }],
            },
          ]}
        />
        <Animated.Image
          source={require("../../assets/images/jackzilla-icon.jpg")}
          style={[
            styles.logo,
            { width: size, height: size, borderRadius: size * 0.22, transform: [{ scale: logoScale }] },
          ]}
          resizeMode="contain"
        />
      </View>

      <View style={styles.bar}>
        <Animated.View style={[styles.barFill, { transform: [{ translateX: barX }] }]} />
      </View>

      {message ? <Text style={styles.message}>{message}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    alignItems: "center",
    justifyContent: "center",
    gap: 18,
  },
  fullScreen: {
    flex: 1,
    backgroundColor: appColors.black,
  },
  compact: {
    paddingVertical: 32,
  },
  logoWrap: {
    alignItems: "center",
    justifyContent: "center",
  },
  ring: {
    position: "absolute",
    borderWidth: 2,
    borderColor: appColors.gold,
  },
  logo: {
    // Soft gold halo behind the mark.
    shadowColor: appColors.gold,
    shadowOpacity: 0.45,
    shadowRadius: 18,
    shadowOffset: { width: 0, height: 0 },
  },
  bar: {
    width: BAR_WIDTH,
    height: 3,
    borderRadius: 2,
    overflow: "hidden",
    backgroundColor: goldAlpha(0.14),
  },
  barFill: {
    width: BAR_SEGMENT,
    height: 3,
    borderRadius: 2,
    backgroundColor: appColors.gold,
  },
  message: {
    color: appColors.mutedDark,
    fontSize: 13,
    letterSpacing: 1.2,
    textTransform: "uppercase",
  },
});
