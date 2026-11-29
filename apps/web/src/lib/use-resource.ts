"use client";
import { useCallback, useEffect, useRef, useState } from "react";
import { request } from "./api-client";
import { useAuth } from "./auth";
export function useResource<T>(path: string | null) {
  const { token } = useAuth();
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const generation = useRef(0);
  const controllerRef = useRef<AbortController | null>(null);
  const reload = useCallback(async () => {
    const current = ++generation.current;
    controllerRef.current?.abort();
    if (!path || !token) {
      setLoading(false);
      return;
    }
    const controller = new AbortController();
    controllerRef.current = controller;
    setLoading(true);
    setError("");
    try {
      const next = await request<T>(path, {
        token,
        signal: controller.signal,
      });
      if (generation.current === current) setData(next);
    } catch (err) {
      if (generation.current === current && !controller.signal.aborted)
        setError(err instanceof Error ? err.message : "Không thể tải dữ liệu.");
    } finally {
      if (generation.current === current) setLoading(false);
    }
  }, [path, token]);
  useEffect(() => {
    setData(null);
    void reload();
    return () => {
      ++generation.current;
      controllerRef.current?.abort();
    };
  }, [reload]);
  return { data, setData, error, setError, loading, reload };
}
