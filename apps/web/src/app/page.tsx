"use client";
import { useAuth } from "@/lib/auth";
import { CommunityFeed } from "@/components/community-feed";
import { SessionsFeed } from "@/components/sessions-feed";
export default function HomePage() {
  const { user, restoring } = useAuth();
  if (restoring) return null;
  return user ? <SessionsFeed /> : <CommunityFeed />;
}
