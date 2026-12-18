import { Alert, Platform } from "react-native";
import { AlertButtonLike, runWebAlert } from "./alertLogic";

/**
 * Drop-in replacement for Alert.alert that also works in the browser build.
 * Native: the normal system dialog. Web: window.confirm / window.alert.
 */
export function showAlert(title: string, message?: string, buttons?: AlertButtonLike[]): void {
  if (Platform.OS === "web") {
    runWebAlert(title, message, buttons, {
      confirm: (m) => window.confirm(m),
      alert: (m) => window.alert(m),
    });
    return;
  }
  Alert.alert(title, message, buttons);
}
