import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import "leaflet/dist/leaflet.css";
import "./globals.css";
import { I18nProvider } from "@/lib/i18n";
import { AppShell } from "@/components/app-shell";
import { NavigationProgress } from "@/components/loading";
import { AuthProvider } from "@/lib/auth";

export const metadata: Metadata = {
  title: "Voi",
  icons: { icon: "/voi-app-icon.png", apple: "/voi-app-icon.png" },
  description: "Tìm kèo cầu lông, rủ bạn ra sân và cùng nhau chơi.",
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover",
  colorScheme: "light dark",
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#f2f2f7" },
    { media: "(prefers-color-scheme: dark)", color: "#000000" },
  ],
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="vi" suppressHydrationWarning>
      <head>
        <script
          dangerouslySetInnerHTML={{
            __html: `try{var r=document.documentElement;r.dataset.theme=localStorage.getItem("voi.theme")||"system";if(localStorage.getItem("voi.token"))r.dataset.authPending="1"}catch{}`,
          }}
        />
      </head>
      <body>
        <NavigationProgress />
        <I18nProvider>
          <AuthProvider>
            <AppShell>{children}</AppShell>
          </AuthProvider>
        </I18nProvider>
      </body>
    </html>
  );
}
