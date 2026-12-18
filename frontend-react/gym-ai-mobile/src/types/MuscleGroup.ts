export const MuscleGroup = {
  CHEST: "CHEST",
  BACK: "BACK",
  BICEP: "BICEP",
  TRICEP: "TRICEP",
  FOREARMS: "FOREARMS",
  SHOULDERS: "SHOULDERS",
  LEG: "LEG",
  CORE: "CORE",
} as const;

export type MuscleGroup = typeof MuscleGroup[keyof typeof MuscleGroup];
