import { AlertTriangle, Award, Calendar, Dumbbell, Play, Plus, Target, TrendingUp, Zap } from "lucide-react-native";
import React, { useCallback, useEffect, useRef, useState } from "react";
import { Image, RefreshControl, ScrollView, StyleSheet, Text, TouchableOpacity, View } from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";
import client from "../../api/client";
import StatsCard from "../../components/StatsCard";
import { useAuth } from "../../context/AuthContext";
import { appColors, goldAlpha } from "../../constants/appColors";
import { CoachInsightDto, PersonalRecordDto, WorkoutHistoryDto } from "@/api/types";
import { useFocusEffect, useRouter } from "expo-router";
import LoadingScreen from "../../components/LoadingScreen";
import ErrorState from "../../components/ErrorState";
import {
  STREAK_DAYS_PER_WEEK,
  computeWeeklyStreak,
  daysWorkedOutThisWeek,
  formatRelativeDate,
  workoutsThisWeek,
} from "../../utils/homeStats";
import { showAlert } from "../../utils/alert";

// Short labels: they have to fit inside a half-width stat card.
const goalLabels: Record<string, string> = {
  CUTTING: "Cutting",
  BULKING: "Bulking",
  BODY_RECOMPOSITION: "Recomp",
};

// "loading" = first load, "ready" = we have a dashboard to show (even if a
// refresh later fails), "error" = first load failed completely.
type DashboardState = "loading" | "ready" | "error";

export default function Home() {
  const { token, user, userError, refreshUser } = useAuth();
  const router = useRouter();
  const [totalWorkouts, setTotalWorkouts] = useState<number>(0);
  const [insights, setInsights] = useState<CoachInsightDto[]>([]);
  const [history, setHistory] = useState<WorkoutHistoryDto[]>([]);
  const [personalRecords, setPersonalRecords] = useState<PersonalRecordDto[]>([]);
  const [dashboardState, setDashboardState] = useState<DashboardState>("loading");
  const [failedRequests, setFailedRequests] = useState(0);
  const [refreshing, setRefreshing] = useState(false);
  // Guards against an older, slower request overwriting a newer one.
  const latestRequest = useRef(0);

  // A different account signed in: drop the previous account's numbers.
  useEffect(() => {
    latestRequest.current++;
    setTotalWorkouts(0);
    setInsights([]);
    setHistory([]);
    setPersonalRecords([]);
    setFailedRequests(0);
    setDashboardState("loading");
  }, [user?.id]);

  const loadDashboard = useCallback(async () => {
    if (!user?.id || !token) return;

    const requestId = ++latestRequest.current;
    const config = { headers: { Authorization: `Bearer ${token}` } };

    const [count, insightsRes, historyRes, prsRes] = await Promise.allSettled([
      client.get<number>(`/api/workout-entry/count/${user.id}`, config),
      client.get<CoachInsightDto[]>("/api/insights", config),
      client.get<WorkoutHistoryDto[]>(`/api/workout-sessions/user/${user.id}/history`, config),
      client.get<PersonalRecordDto[]>(`/api/personal-records/user/${user.id}`, config),
    ]);

    if (requestId !== latestRequest.current) return;

    if (count.status === "fulfilled") setTotalWorkouts(count.value.data);
    if (insightsRes.status === "fulfilled") setInsights(insightsRes.value.data);
    if (historyRes.status === "fulfilled") setHistory(historyRes.value.data);
    if (prsRes.status === "fulfilled") setPersonalRecords(prsRes.value.data);

    const failed = [count, insightsRes, historyRes, prsRes].filter((r) => r.status === "rejected").length;
    setFailedRequests(failed);
    // Only treat it as a hard error if nothing at all loaded the first time.
    setDashboardState((prev) => (failed === 4 && prev === "loading" ? "error" : "ready"));
  }, [user?.id, token]);

  // Reload every time the Home tab regains focus, so stats, streak and
  // recent lists reflect workouts logged on other tabs.
  useFocusEffect(
    useCallback(() => {
      loadDashboard();
    }, [loadDashboard])
  );

  const onRefresh = useCallback(async () => {
    setRefreshing(true);
    await loadDashboard();
    setRefreshing(false);
  }, [loadDashboard]);

  const retryFirstLoad = useCallback(() => {
    setDashboardState("loading");
    loadDashboard();
  }, [loadDashboard]);

  // Profile still loading - or it failed (offline / server down): offer a retry
  // instead of spinning forever.
  if (!user) {
    return userError ? (
      <ErrorState
        title="Can't reach the server"
        message="We couldn't load your profile. Check your connection and try again."
        onRetry={refreshUser}
      />
    ) : (
      <LoadingScreen />
    );
  }

  if (dashboardState === "loading") {
    return <LoadingScreen />;
  }

  if (dashboardState === "error") {
    return (
      <ErrorState
        title="Couldn't load your dashboard"
        message="Check your connection and try again."
        onRetry={retryFirstLoad}
      />
    );
  }

  const completedAtDates = history.map((h) => h.completedAt);
  const thisWeekCount = workoutsThisWeek(completedAtDates);
  const streak = computeWeeklyStreak(completedAtDates);
  const daysThisWeek = daysWorkedOutThisWeek(completedAtDates);
  const recentWorkouts = history.slice(0, 3);
  const recentPRs = [...personalRecords]
    .sort((a, b) => new Date(b.achievedAt).getTime() - new Date(a.achievedAt).getTime())
    .slice(0, 3);

  const askCoachAboutInsight = (insight: CoachInsightDto) => {
    router.push({
      pathname: "/coach",
      params: {
        insightId: String(insight.id),
        insightExerciseName: insight.exerciseName ?? "",
        insightMessage: insight.message,
        insightNonce: String(Date.now()),
      },
    });
  };

  const dismissInsight = (insight: CoachInsightDto) => {
    const performDismiss = async () => {
      try {
        await client.patch(`/api/insights/${insight.id}/resolve`, {}, {
          headers: { Authorization: `Bearer ${token}` },
        });
        setInsights((prev) => prev.filter((i) => i.id !== insight.id));
      } catch (err) {
        console.error("Failed to dismiss insight:", err);
        showAlert("Couldn't dismiss", "Something went wrong. Please try again.");
      }
    };

    showAlert(
      "Dismiss this insight?",
      "You won't get this alert again once dismissed.",
      [
        { text: "Cancel", style: "cancel" },
        { text: "Dismiss", style: "destructive", onPress: performDismiss },
      ]
    );
  };

  return (
      <SafeAreaView style={styles.screen} edges={["top", "left", "right"]}>
        <ScrollView
          contentContainerStyle={styles.content}
          refreshControl={
            <RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor={appColors.gold} colors={[appColors.gold]} />
          }
        >
        <View style={styles.brandRow}>
          <Image
            source={require("../../../assets/images/jackzilla-icon.jpg")}
            style={styles.brandIcon}
            resizeMode="contain"
          />
          <Image
            source={require("../../../assets/images/jackzilla-wordmark.png")}
            style={styles.brandWordmark}
            resizeMode="contain"
          />
        </View>

        <Text style={styles.greeting}>
          Welcome back{user.firstName ? ", " : ""}
          {user.firstName ? <Text style={styles.greetingName}>{user.firstName}</Text> : null}
        </Text>

        {failedRequests > 0 && (
          <View style={styles.banner}>
            <Text style={styles.bannerText}>Some of your data couldn't be loaded.</Text>
            <TouchableOpacity onPress={onRefresh}>
              <Text style={styles.bannerLink}>Retry</Text>
            </TouchableOpacity>
          </View>
        )}

        <View style={styles.statsGrid}>
          <StatsCard
            title="Total Workouts"
            value={<Text style={styles.gold}>{totalWorkouts}</Text>}
            icon={<Zap color={appColors.gold} size={18} />}
          />
          <StatsCard
            title="This Week"
            value={<Text style={styles.gold}>{thisWeekCount}</Text>}
            icon={<Calendar color={appColors.gold} size={18} />}
          />
        </View>
        <View style={styles.statsGrid}>
          <StatsCard
            title="Current Goal"
            value={
              <Text style={styles.gold}>
                {(user?.userGoal && goalLabels[user.userGoal]) || user?.userGoal || "-"}
              </Text>
            }
            icon={<Target color={appColors.gold} size={18} />}
          />
          <StatsCard
            title="Streak"
            value={<Text style={styles.gold}>{streak} {streak === 1 ? "week" : "weeks"}</Text>}
            caption={`${Math.min(daysThisWeek, STREAK_DAYS_PER_WEEK)}/${STREAK_DAYS_PER_WEEK} days this week`}
            icon={<TrendingUp color={appColors.gold} size={18} />}
          />
        </View>

        <TouchableOpacity
          style={styles.startButton}
          onPress={() => router.push("/workout")}
          accessibilityRole="button"
          accessibilityLabel="Start a workout"
        >
          <Play color={appColors.black} size={18} fill={appColors.black} />
          <Text style={styles.startButtonText}>Start a workout</Text>
        </TouchableOpacity>

        {insights.map((insight) => (
          <View key={insight.id} style={styles.insightRow}>
            <AlertTriangle color={appColors.gold} size={18} />
            <View style={{ flex: 1 }}>
              {insight.exerciseName && (
                <Text style={styles.insightExercise}>{insight.exerciseName}</Text>
              )}
              <Text style={styles.insightMessage}>{insight.message}</Text>
              <View style={styles.insightActions}>
                <TouchableOpacity onPress={() => askCoachAboutInsight(insight)}>
                  <Text style={styles.insightActionGold}>Ask Jack</Text>
                </TouchableOpacity>
                <TouchableOpacity onPress={() => dismissInsight(insight)}>
                  <Text style={styles.insightActionMuted}>Dismiss</Text>
                </TouchableOpacity>
              </View>
            </View>
          </View>
        ))}

        <View>
          <View style={styles.sectionHeader}>
            <Text style={styles.sectionTitle}>Recent Workouts</Text>
            {recentWorkouts.length > 0 && (
              <TouchableOpacity onPress={() => router.push("/workout")}>
                <Text style={styles.sectionLink}>View all</Text>
              </TouchableOpacity>
            )}
          </View>
          <View style={styles.card}>
            {recentWorkouts.length > 0 ? (
              recentWorkouts.map((entry, index) => (
                <View key={entry.workoutEntryId}>
                  <View style={styles.listRow}>
                    <View style={styles.listIconBadge}>
                      <Dumbbell color={appColors.gold} size={16} />
                    </View>
                    <View style={{ flex: 1 }}>
                      <Text style={styles.recentWorkoutName}>{entry.workoutName}</Text>
                      <Text style={styles.muted}>{formatRelativeDate(entry.completedAt)}</Text>
                    </View>
                    <Text style={styles.listMetaMuted}>{entry.totalSets} {entry.totalSets === 1 ? "set" : "sets"}</Text>
                  </View>
                  {index < recentWorkouts.length - 1 && <View style={styles.listDivider} />}
                </View>
              ))
            ) : (
              <View style={styles.emptyState}>
                <View style={styles.plusCircle}>
                  <Plus color={appColors.muted} size={28} />
                </View>
                <Text style={styles.emptyTitle}>Add a workout</Text>
                <Text style={styles.muted}>Start your fitness journey!</Text>
              </View>
            )}
          </View>
        </View>

        <View>
          <View style={styles.sectionHeader}>
            <Text style={styles.sectionTitle}>Recent PRs</Text>
            {recentPRs.length > 0 && (
              <TouchableOpacity onPress={() => router.push("/personal-records")}>
                <Text style={styles.sectionLink}>View all</Text>
              </TouchableOpacity>
            )}
          </View>
          <View style={styles.card}>
            {recentPRs.length > 0 ? (
              recentPRs.map((pr, index) => (
                <View key={pr.exerciseId}>
                  <View style={styles.listRow}>
                    <View style={styles.listIconBadge}>
                      <Zap color={appColors.gold} size={16} />
                    </View>
                    <View style={{ flex: 1 }}>
                      <Text style={styles.recentWorkoutName}>{pr.exerciseName}</Text>
                      <Text style={styles.muted}>{formatRelativeDate(pr.achievedAt)}</Text>
                    </View>
                    <Text style={styles.recentWorkoutMeta}>
                      {pr.weight}kg x {pr.reps}
                    </Text>
                  </View>
                  {index < recentPRs.length - 1 && <View style={styles.listDivider} />}
                </View>
              ))
            ) : (
              <View style={styles.emptyState}>
                <View style={styles.plusCircle}>
                  <Award color={appColors.muted} size={28} />
                </View>
                <Text style={styles.emptyTitle}>No PRs yet</Text>
                <Text style={styles.muted}>Log a heavy set to set your first record!</Text>
              </View>
            )}
          </View>
        </View>
        </ScrollView>
      </SafeAreaView>
    );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    backgroundColor: appColors.black,
  },
  content: {
    padding: 20,
    gap: 16,
  },
  greeting: {
    color: appColors.muted,
    fontSize: 15,
    marginTop: -4,
  },
  greetingName: {
    color: appColors.white,
    fontWeight: "600",
  },
  banner: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    borderWidth: 1,
    borderColor: goldAlpha(0.2),
    backgroundColor: goldAlpha(0.06),
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
  },
  bannerText: {
    color: appColors.muted,
    fontSize: 13,
    flex: 1,
  },
  bannerLink: {
    color: appColors.gold,
    fontWeight: "600",
    fontSize: 13,
    marginLeft: 12,
  },
  startButton: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
    gap: 8,
    backgroundColor: appColors.gold,
    borderRadius: 12,
    paddingVertical: 14,
  },
  startButtonText: {
    color: appColors.black,
    fontSize: 15,
    fontWeight: "700",
  },
  h1: {
    color: appColors.white,
    fontSize: 22,
    fontWeight: "600",
  },
  brandRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: 2,
  },
  brandIcon: {
    width: 56,
    height: 56,
    borderRadius: 10,
  },
  brandWordmark: {
    width: 130,
    height: 52,
  },
  h2: {
    color: appColors.gold,
    fontSize: 17,
    fontWeight: "600",
    marginBottom: 8,
  },
  muted: {
    color: appColors.muted,
  },
  gold: {
    color: appColors.gold,
  },
  statsGrid: {
    flexDirection: "row",
    gap: 12,
  },
  card: {
    backgroundColor: appColors.cardBg,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: goldAlpha(0.1),
    padding: 18,
  },
  emptyState: {
    alignItems: "center",
    paddingVertical: 24,
    gap: 6,
  },
  plusCircle: {
    width: 56,
    height: 56,
    borderRadius: 28,
    borderWidth: 2,
    borderColor: "#3f3f46",
    borderStyle: "dashed",
    alignItems: "center",
    justifyContent: "center",
    marginBottom: 8,
  },
  emptyTitle: {
    color: appColors.ink,
    fontSize: 16,
  },
  sectionHeader: {
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "center",
    marginBottom: 10,
  },
  sectionTitle: {
    color: appColors.white,
    fontSize: 16,
    fontWeight: "600",
  },
  sectionLink: {
    color: appColors.gold,
    fontSize: 13,
    fontWeight: "500",
  },
  listRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: 12,
    paddingVertical: 10,
  },
  listIconBadge: {
    width: 36,
    height: 36,
    borderRadius: 10,
    backgroundColor: goldAlpha(0.15),
    alignItems: "center",
    justifyContent: "center",
  },
  listDivider: {
    height: 1,
    backgroundColor: goldAlpha(0.08),
  },
  listMetaMuted: {
    color: appColors.muted,
    fontSize: 12.5,
  },
  recentWorkoutName: {
    color: appColors.ink,
    fontWeight: "600",
    fontSize: 15,
    marginBottom: 2,
  },
  recentWorkoutMeta: {
    color: appColors.gold,
    fontWeight: "600",
    fontSize: 13,
  },
  insightRow: {
    flexDirection: "row",
    alignItems: "flex-start",
    gap: 10,
    borderWidth: 1,
    borderColor: goldAlpha(0.15),
    borderRadius: 10,
    padding: 12,
  },
  insightExercise: {
    color: appColors.ink,
    fontWeight: "600",
    marginBottom: 2,
  },
  insightMessage: {
    color: appColors.muted,
    fontSize: 13,
  },

  insightActions: {
    flexDirection: "row",
    gap: 16,
    marginTop: 8,
  },
  insightActionGold: {
    color: appColors.gold,
    fontSize: 12.5,
    fontWeight: "600",
  },
  insightActionMuted: {
    color: appColors.mutedDark,
    fontSize: 12.5,
  },
});
