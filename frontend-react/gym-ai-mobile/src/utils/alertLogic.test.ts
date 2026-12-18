import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { runWebAlert } from "./alertLogic.ts";

function setup(confirmAnswer: boolean) {
  const calls: string[] = [];
  return {
    calls,
    dialogs: {
      confirm: (m: string) => {
        calls.push(`confirm:${m}`);
        return confirmAnswer;
      },
      alert: (m: string) => {
        calls.push(`alert:${m}`);
      },
    },
  };
}

describe("runWebAlert", () => {
  it("runs the action button when the user confirms", () => {
    const { calls, dialogs } = setup(true);
    let deleted = false;
    runWebAlert("Delete chat?", "This can't be undone.", [
      { text: "Cancel", style: "cancel", onPress: () => calls.push("cancelled") },
      { text: "Delete", style: "destructive", onPress: () => { deleted = true; } },
    ], dialogs);
    assert.equal(deleted, true);
    assert.deepEqual(calls, ["confirm:Delete chat?\n\nThis can't be undone."]);
  });

  it("runs the cancel button (and not the action) when the user declines", () => {
    const { calls, dialogs } = setup(false);
    let deleted = false;
    runWebAlert("Delete?", undefined, [
      { text: "Cancel", style: "cancel", onPress: () => calls.push("cancelled") },
      { text: "Delete", style: "destructive", onPress: () => { deleted = true; } },
    ], dialogs);
    assert.equal(deleted, false);
    assert.deepEqual(calls, ["confirm:Delete?", "cancelled"]);
  });

  it("shows a plain alert for an informational message", () => {
    const { calls, dialogs } = setup(true);
    runWebAlert("Couldn't delete", "Try again.", undefined, dialogs);
    assert.deepEqual(calls, ["alert:Couldn't delete\n\nTry again."]);
  });

  it("does not crash when the cancel button has no handler", () => {
    const { dialogs } = setup(false);
    assert.doesNotThrow(() =>
      runWebAlert("Sure?", undefined, [{ style: "cancel" }, { text: "Yes", onPress: () => {} }], dialogs)
    );
  });
});
