// Run with: npm test   (uses Node's built-in test runner, no extra packages)
import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  computeWeeklyStreak,
  daysWorkedOutThisWeek,
  formatRelativeDate,
  startOfWeek,
  toDateKey,
  workoutsThisWeek,
} from "./homeStats.ts";

// Wednesday 2026-12-16, 12:00 local time. Week starts Monday 2026-12-14.
const NOW = new Date(2026, 11, 16, 12, 0, 0);
// Local-time ISO strings WITHOUT a zone suffix - exactly how the backend's LocalDateTime arrives.
const at = (y: number, m: number, d: number, h = 10) =>
  `${y}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}T${String(h).padStart(2, "0")}:00:00`;

describe("startOfWeek", () => {
  it("returns the Monday at local midnight", () => {
    const monday = startOfWeek(NOW);
    assert.equal(toDateKey(monday), "2026-12-14");
    assert.equal(monday.getHours(), 0);
  });

  it("treats Sunday as the end of the week, not the start", () => {
    const sunday = new Date(2026, 11, 20, 18, 0, 0);
    assert.equal(toDateKey(startOfWeek(sunday)), "2026-12-14");
  });
});

describe("toDateKey", () => {
  it("uses the local calendar day, not UTC", () => {
    // 23:30 local is a different UTC day in many timezones - the key must still be the local day.
    const lateEvening = new Date(2026, 11, 16, 23, 30, 0);
    assert.equal(toDateKey(lateEvening), "2026-12-16");
    const justAfterMidnight = new Date(2026, 11, 17, 0, 15, 0);
    assert.equal(toDateKey(justAfterMidnight), "2026-12-17");
  });
});

describe("computeWeeklyStreak", () => {
  it("is 0 with no workouts", () => {
    assert.equal(computeWeeklyStreak([], NOW), 0);
  });

  it("does not break the streak just because the current week is still in progress", () => {
    // Two full past weeks with 3 days each, current week has only 1 day so far.
    const dates = [
      at(2026, 12, 7), at(2026, 12, 8), at(2026, 12, 9),   // week of Dec 7
      at(2026, 11, 30), at(2026, 12, 1), at(2026, 12, 2),  // week of Nov 30
      at(2026, 12, 14),                                    // this week, 1 day
    ];
    assert.equal(computeWeeklyStreak(dates, NOW), 2);
  });

  it("counts the current week once it reaches 3 distinct days", () => {
    const dates = [at(2026, 12, 14), at(2026, 12, 15), at(2026, 12, 16)];
    assert.equal(computeWeeklyStreak(dates, NOW), 1);
  });

  it("counts distinct days, not workouts (two workouts in one day is one day)", () => {
    const dates = [at(2026, 12, 14, 8), at(2026, 12, 14, 18), at(2026, 12, 15)];
    assert.equal(computeWeeklyStreak(dates, NOW), 0);
  });

  it("breaks when a fully past week fell short", () => {
    const dates = [
      at(2026, 11, 30), at(2026, 12, 1), at(2026, 12, 2), // Nov 30 week: 3 days
      at(2026, 12, 7), at(2026, 12, 8),                   // Dec 7 week: only 2 days -> breaks
    ];
    assert.equal(computeWeeklyStreak(dates, NOW), 0);
  });

  it("keeps a Sunday-night workout in the week it belongs to", () => {
    // Sun Dec 13 23:30 belongs to the week of Dec 7, not the week of Dec 14.
    const dates = [at(2026, 12, 7), at(2026, 12, 8), at(2026, 12, 13, 23)];
    assert.equal(computeWeeklyStreak(dates, NOW), 1);
  });

  it("ignores unparseable dates instead of crashing", () => {
    assert.equal(computeWeeklyStreak(["not-a-date"], NOW), 0);
  });
});

describe("weekly counts", () => {
  const dates = [at(2026, 12, 13, 23), at(2026, 12, 14), at(2026, 12, 14, 18), at(2026, 12, 16)];

  it("workoutsThisWeek counts every workout since Monday", () => {
    assert.equal(workoutsThisWeek(dates, NOW), 3);
  });

  it("daysWorkedOutThisWeek counts distinct days since Monday", () => {
    assert.equal(daysWorkedOutThisWeek(dates, NOW), 2);
  });
});

describe("formatRelativeDate", () => {
  it("says Today / Yesterday / N days ago", () => {
    assert.equal(formatRelativeDate(at(2026, 12, 16, 7), NOW), "Today");
    assert.equal(formatRelativeDate(at(2026, 12, 15, 22), NOW), "Yesterday");
    assert.equal(formatRelativeDate(at(2026, 12, 13), NOW), "3 days ago");
  });

  it("falls back to a short date after a week", () => {
    const out = formatRelativeDate(at(2026, 11, 1), NOW);
    assert.ok(!out.includes("ago") && out !== "Today" && out !== "Yesterday");
  });
});
