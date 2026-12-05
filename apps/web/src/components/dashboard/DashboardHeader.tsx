"use client";
import { useEffect, useRef, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import User from "../auth/User";
import { Input } from "../ui/input";
import { SidebarTrigger } from "../ui/sidebar";

export function DashboardHeader() {
  const pathname = usePathname();
  const router = useRouter();
  const input = useRef<HTMLInputElement>(null);
  const [query, setQuery] = useState("");
  const workspaceId = pathname.match(/\/workspaces\/([^/]+)/)?.[1];
  useEffect(() => {
    const shortcut = (event: KeyboardEvent) => {
      if (event.key === "/" && !["INPUT", "TEXTAREA"].includes((event.target as HTMLElement).tagName)) {
        event.preventDefault();
        input.current?.focus();
      }
    };
    window.addEventListener("keydown", shortcut);
    return () => window.removeEventListener("keydown", shortcut);
  }, []);
  return (
    <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b bg-background/90 px-6 backdrop-blur">
      <SidebarTrigger />
      <form className="ml-4 flex flex-1 items-center justify-between gap-3" onSubmit={(event) => {
        event.preventDefault();
        if (workspaceId && query.trim()) router.push(`/dashboard/workspaces/${workspaceId}/search?q=${encodeURIComponent(query.trim())}&mode=hybrid`);
      }}>
        <Input ref={input} aria-label="Search workspace" placeholder={workspaceId ? "Search workspace (press /)" : "Open a workspace to search"} disabled={!workspaceId} className="flex-1" value={query} onChange={(event) => setQuery(event.target.value)} />
        <User />
      </form>
    </header>
  );
}
