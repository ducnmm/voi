"use client";
import { useI18n } from "@/lib/i18n";
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useLayoutEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import { ApiError, api, request } from "./api-client";
import type { AuthResponse, UserProfile } from "./api-types";
const useIsoLayoutEffect =
  typeof window !== "undefined" ? useLayoutEffect : useEffect;
function clearAuthPending() {
  if (typeof document !== "undefined")
    delete document.documentElement.dataset.authPending;
}
function readStoredUser(): UserProfile | null {
  try {
    const raw = localStorage.getItem("voi.user");
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<UserProfile> | null;
    if (
      parsed &&
      typeof parsed.id === "string" &&
      typeof parsed.displayName === "string"
    ) {
      return parsed as UserProfile;
    }
  } catch {
    // Ignore corrupted cached profile and fall back to /me.
  }
  return null;
}
interface AuthState {
  token: string | null;
  user: UserProfile | null;
  ready: boolean;
  restoring: boolean;
  signIn: (email: string, displayName?: string) => Promise<void>;
  signInWithGoogle: (credential?: string) => Promise<void>;
  signInWithApple: (
    identityToken: string,
    nonce: string,
    fullName?: string,
  ) => Promise<void>;
  signOut: () => void;
  updateUser: (user: UserProfile) => void;
}
const AuthContext = createContext<AuthState | null>(null);
export function AuthProvider({ children }: { children: ReactNode }) {
  const { t } = useI18n();

  const [token, setToken] = useState<string | null>(null);
  const [user, setUser] = useState<UserProfile | null>(null);
  const [ready, setReady] = useState(false);
  const [restoring, setRestoring] = useState(false);
  const updateUser = useCallback((next: UserProfile) => {
    localStorage.setItem("voi.user", JSON.stringify(next));
    setUser(next);
  }, []);
  const clear = useCallback(() => {
    ["voi.token", "voi.user", "voi.refresh"].forEach((key) =>
      localStorage.removeItem(key),
    );
    clearAuthPending();
    setToken(null);
    setUser(null);
  }, []);
  useIsoLayoutEffect(() => {
    let active = true;
    let controller: AbortController | null = null;
    let timeout: number | undefined;
    const stored = localStorage.getItem("voi.token");
    if (stored) {
      const cached = readStoredUser();
      if (cached) {
        setToken(stored);
        setUser(cached);
        setReady(true);
        clearAuthPending();
      } else {
        setRestoring(true);
        clearAuthPending();
      }
      controller = new AbortController();
      timeout = window.setTimeout(() => controller?.abort(), 6000);
      api
        .me(stored, controller.signal)
        .then(({ user: fresh }) => {
          if (active) {
            setToken(localStorage.getItem("voi.token") ?? stored);
            updateUser(fresh);
          }
        })
        .catch((err) => {
          if (!active) return;
          if (
            !cached ||
            (err instanceof ApiError && (err.status === 401 || err.status === 403))
          ) {
            clear();
          }
        })
        .finally(() => {
          window.clearTimeout(timeout);
          if (active) {
            setRestoring(false);
            setReady(true);
            clearAuthPending();
          }
        });
    } else {
      clear();
      setRestoring(false);
      setReady(true);
    }
    window.addEventListener("voi:expired", clear);
    return () => {
      active = false;
      window.clearTimeout(timeout);
      controller?.abort();
      window.removeEventListener("voi:expired", clear);
    };
  }, [clear, updateUser]);
  const accept = useCallback(
    (result: AuthResponse) => {
      const access = result.accessToken ?? result.token;
      if (!access) throw new Error(t("Thiếu phiên đăng nhập."));
      localStorage.setItem("voi.token", access);
      localStorage.setItem("voi.refresh", result.refreshToken);
      clearAuthPending();
      setRestoring(false);
      setReady(true);
      setToken(access);
      updateUser(result.user);
    },
    [t, updateUser],
  );
  const signIn = useCallback(
    async (email: string, displayName?: string) => {
      accept(await api.devLogin(email, displayName));
    },
    [accept],
  );
  const signInWithGoogle = useCallback(
    async (credential?: string) => {
      if (!credential) throw new Error(t("Vui lòng chọn tài khoản Google."));
      accept(
        await request<AuthResponse>("/auth/google", {
          method: "POST",
          body: { idToken: credential },
        }),
      );
    },
    [accept],
  );
  const signInWithApple = useCallback(
    async (identityToken: string, nonce: string, fullName?: string) => {
      accept(
        await request<AuthResponse>("/auth/apple", {
          method: "POST",
          body: { identityToken, nonce, fullName },
        }),
      );
    },
    [accept],
  );
  const signOut = useCallback(() => {
    const refreshToken = localStorage.getItem("voi.refresh");
    if (refreshToken)
      void request("/auth/logout", {
        method: "POST",
        body: { refreshToken },
      }).catch(() => undefined);
    clear();
  }, [clear]);
  const value = useMemo(
    () => ({
      token,
      user,
      ready,
      restoring,
      signIn,
      signInWithGoogle,
      signInWithApple,
      signOut,
      updateUser,
    }),
    [
      token,
      user,
      ready,
      restoring,
      signIn,
      signInWithGoogle,
      signInWithApple,
      signOut,
      updateUser,
    ],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
export function useAuth() {
  const value = useContext(AuthContext);
  if (!value) throw new Error("AuthProvider missing");
  return value;
}
