"use client";

import { useParams } from "next/navigation";
import { RequireAuth } from "@/components/require-auth";
import { SessionView } from "@/components/session-view";

export default function SessionPage() {
  return (
    <RequireAuth>
      <SessionRoute />
    </RequireAuth>
  );
}

function SessionRoute() {
  const params = useParams<{ sessionId: string }>();
  return <SessionView sessionId={params.sessionId} />;
}
