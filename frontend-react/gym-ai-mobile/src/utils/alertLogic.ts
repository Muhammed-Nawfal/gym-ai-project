// Pure logic behind the cross-platform alert (see alert.ts). Kept import-free
// so it can be unit tested with plain `node --test`.
//
// Why this exists: react-native-web's Alert.alert() is a silent no-op, so every
// "Are you sure?" dialog (delete chat, dismiss insight, delete workout...)
// would do nothing in the browser. On web we fall back to the browser's own
// confirm()/alert() dialogs instead.

export type AlertButtonLike = {
  text?: string;
  style?: "default" | "cancel" | "destructive";
  onPress?: () => void | Promise<void>;
};

export type WebDialogs = {
  confirm: (message: string) => boolean;
  alert: (message: string) => void;
};

export function runWebAlert(
  title: string,
  message: string | undefined,
  buttons: AlertButtonLike[] | undefined,
  dialogs: WebDialogs
): void {
  const text = message ? `${title}\n\n${message}` : title;
  const list = buttons ?? [];
  const cancel = list.find((b) => b.style === "cancel");
  const actions = list.filter((b) => b !== cancel);

  // Informational alert: nothing to choose between.
  if (actions.length === 0 || (list.length === 1 && !cancel)) {
    dialogs.alert(text);
    void actions[0]?.onPress?.();
    return;
  }

  // Confirmation: OK runs the (first) action button, Cancel runs the cancel button.
  if (dialogs.confirm(text)) {
    void actions[0].onPress?.();
  } else {
    void cancel?.onPress?.();
  }
}
