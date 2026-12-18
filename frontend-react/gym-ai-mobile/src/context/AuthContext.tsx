import AsyncStorage from "@react-native-async-storage/async-storage";
import React, { createContext, useCallback, useContext, useEffect, useState } from "react";
import client, { setUnauthorizedHandler } from "../api/client";

interface AuthContextType {
  token: string | null;
  user: AuthUser | null;
  isLoading: boolean;
  // true when we have a token but couldn't load the profile (e.g. offline) -
  // lets screens show a retry instead of waiting forever.
  userError: boolean;
  refreshUser: () => Promise<void>;
  setToken: (token: string | null) => Promise<void>;
  logout: () => void;
}

interface AuthUser {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  userName: string;
  profilePictureUrl?: string;
  height?: number;
  weight?: number;
  goalWeight?: number;
  userGoal?: string;
  skillLevel?: string;
  dob?: string;
  createdAt?: string;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({
  children,
}) => {
  const [token, setTokenState] = useState<string | null>(null);
  const [user, setUser] = useState<AuthUser | null>(null);
  // True until we've checked AsyncStorage for a saved token. Screens that
  // decide whether to show login vs. the main app should wait for this to
  // become false first, otherwise they'd briefly flash the login screen
  // even when a valid saved token exists.
  const [isLoading, setIsLoading] = useState(true);
  const [userError, setUserError] = useState(false);

  useEffect(() => {
    AsyncStorage.getItem("authToken")
      .then((storedToken) => {
        if (storedToken) {
          setTokenState(storedToken);
        }
      })
      .finally(() => setIsLoading(false));
  }, []);

  const refreshUser = useCallback(async () => {
    if (!token) {
      setUser(null);
      setUserError(false);
      return;
    }

    setUserError(false);
    try {
      const res = await client.get("/api/users/me", {
        headers: { Authorization: `Bearer ${token}` },
      });
      setUser(res.data);
    } catch {
      // 401/403 is handled by the axios interceptor (it logs the user out);
      // anything else (network down, server error) surfaces as userError.
      setUser(null);
      setUserError(true);
    }
  }, [token]);

  useEffect(() => {
    refreshUser();
  }, [refreshUser]);

  const setToken = async (newToken: string | null) => {
    if (newToken) {
      await AsyncStorage.setItem("authToken", newToken);
    } else {
      await AsyncStorage.removeItem("authToken");
    }
    setTokenState(newToken);
  };

  const logout = () => {
    setToken(null);
  };

  useEffect(() => {
    setUnauthorizedHandler(logout);
  }, []);

  return (
    <AuthContext.Provider value={{ token, user, isLoading, userError, refreshUser, setToken, logout }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = (): AuthContextType => {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth must be used within an AuthProvider");
  }
  return ctx;
};
