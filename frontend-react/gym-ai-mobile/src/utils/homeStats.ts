// Pure date/streak helpers for the home dashboard. Kept free of React and
// imports so they can be unit tested with plain `node --test`
// (see homeStats.test.ts).
//
// All "which day / which week" decisions use the user's LOCAL calendar. Using
// toISOString() here would bucket by UTC and push a late-evening workout onto
// the next (or previous) day - or week - for anyone away from UTC.

export const STREAK_DAYS_PER_WEEK = 3;

/** Midnight (local) on the Monday of the week containing `date`. */
export function startOfWeek(date: Date): Date {
  const d = new Date(date);
  const day = d.getDay();
  const diffToMonday = day === 0 ? -6 : 1 - day;
  d.setDate(d.getDate() + diffToMonday);
  d.setHours(0, 0, 0, 0);
  return d;
}

/** "YYYY-MM-DD" for the local calendar day of `date`. */
export function toDateKey(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

/** Map of week key (its Monday) -> set of distinct local days worked out in that week. */
export function daysWorkedOutByWeek(completedAtDates: string[]): Map<string, Set<string>> {
  const byWeek = new Map<string, Set<string>>();
  for (const iso of completedAtDates) {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) continue;
    const weekKey = toDateKey(startOfWeek(date));
    const dayKey = toDateKey(date);
    if (!byWeek.has(weekKey)) byWeek.set(weekKey, new Set());
    byWeek.get(weekKey)!.add(dayKey);
  }
  return byWeek;
}

// A week counts toward the streak once the user has hit STREAK_DAYS_PER_WEEK
// distinct workout days in it. The current (in-progress) week never breaks
// the streak just for not having hit the threshold yet - only a fully past
// week that fell short does.
export function computeWeeklyStreak(completedAtDates: string[], now: Date = new Date()): number {
  const byWeek = daysWorkedOutByWeek(completedAtDates);
  const cursor = startOfWeek(now);

  let streak = 0;
  if ((byWeek.get(toDateKey(cursor))?.size ?? 0) >= STREAK_DAYS_PER_WEEK) {
    streak++;
  }
  cursor.setDate(cursor.getDate() - 7);
  while ((byWeek.get(toDateKey(cursor))?.size ?? 0) >= STREAK_DAYS_PER_WEEK) {
    streak++;
    cursor.setDate(cursor.getDate() - 7);
  }
  return streak;
}

/** Number of distinct workout days so far in the week containing `now`. */
export function daysWorkedOutThisWeek(completedAtDates: string[], now: Date = new Date()): number {
  return daysWorkedOutByWeek(completedAtDates).get(toDateKey(startOfWeek(now)))?.size ?? 0;
}

/** Number of workouts completed on or after the Monday of the current week. */
export function workoutsThisWeek(completedAtDates: string[], now: Date = new Date()): number {
  const weekStart = startOfWeek(now);
  return completedAtDates.filter((iso) => new Date(iso) >= weekStart).length;
}

export function formatRelativeDate(isoString: string, now: Date = new Date()): string {
  const target = new Date(isoString);
  target.setHours(0, 0, 0, 0);
  const today = new Date(now);
  today.setHours(0, 0, 0, 0);
  const diffDays = Math.round((today.getTime() - target.getTime()) / 86400000);
  if (diffDays <= 0) return "Today";
  if (diffDays === 1) return "Yesterday";
  if (diffDays < 7) return `${diffDays} days ago`;
  return new Date(isoString).toLocaleDateString(undefined, { month: "short", day: "numeric" });
}
