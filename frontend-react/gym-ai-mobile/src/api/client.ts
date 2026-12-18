import axios from "axios";
import { router } from "expo-router";
import { Platform } from "react-native";

const baseURL =
  process.env.EXPO_PUBLIC_API_URL ??
  Platform.select({
    android: "http://10.0.2.2:8080",
    default: "http://localhost:8080",
  });

/**
 * The server stores uploaded files as relative paths (e.g. "/uploads/profile-pictures/x.png").
 * Images need a full URL, so prefix the API address. Absolute URLs pass through untouched.
 */
export const resolveMediaUrl = (path?: string | null): string | undefined => {
  if (!path) return undefined;
  if (/^https?:\/\//i.test(path)) return path;
  return `${baseURL}${path.startsWith("/") ? "" : "/"}${path}`;
};

const client = axios.create({
  baseURL,
});

// AuthContext registers itself here so the interceptor below can clear the
// stored token without importing a React context into a plain module.
let onUnauthorized: (() => void) | null = null;

export const setUnauthorizedHandler = (handler: () => void) => {
  onUnauthorized = handler;
};

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const url: string = error.config?.url ?? "";

    // /api/auth/* is unauthenticated (login/register/check-availability), so
    // a 401/403 there means "bad credentials", not "expired session" - let
    // the screen that made the call handle it instead of bouncing to login.
    if ((status === 401 || status === 403) && !url.startsWith("/api/auth/")) {
      onUnauthorized?.();
      router.replace("/login");
    }

    return Promise.reject(error);
  }
);

/**
 * Fire-and-forget ping that wakes a sleeping free-tier backend (e.g. Render, ~1 min cold start)
 * as soon as the app opens, so it is usually ready by the time the user has typed their login.
 */
export const wakeBackend = () => {
  client.get("/api/health", { timeout: 120000 }).catch(() => {});
};

export default client;
