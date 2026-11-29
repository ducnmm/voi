"use client";
import type { ReactNode } from "react";
import { useAuth } from "@/lib/auth";
import { LoginScreen } from "./login-screen";

/** Gates a route behind sign-in; unauthenticated users see the login screen. */
export function RequireAuth({ children }: { children: ReactNode }) {
  const { user, restoring } = useAuth();

  if (restoring) return null;
  if (!user) return <LoginScreen />;

  return <>{children}</>;
}
