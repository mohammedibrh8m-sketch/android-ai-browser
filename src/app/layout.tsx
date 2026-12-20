import type { Metadata } from "next";
import type { ReactNode } from "react";
import "./globals.css";

export const metadata: Metadata = {
  title: "Mohammed Ibrahim AI — Android Chrome task agent",
  description:
    "Android Studio project for an AI browser agent that understands tasks, verifies outcomes and captures one evidence screenshot after verified completion.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="bg-[#0B0F1A] text-slate-100 antialiased">{children}</body>
    </html>
  );
}
