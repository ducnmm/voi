"use client";

export function ErrorNote({ message }: { message: string }) {
  return (
    <div
      role="alert"
      className="rounded-xl border border-red-200 bg-red-50 px-3 py-2 type-callout text-red-700"
    >
      {message}
    </div>
  );
}
