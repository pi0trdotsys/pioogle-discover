import { Link } from "@tanstack/react-router";
import { tr } from "@/lib/i18n";
import { Newspaper, Smartphone, LayoutGrid, Rss, Settings } from "lucide-react";

const ITEMS = [
  { to: "/", label: tr("Feed"), icon: Newspaper },
  { to: "/overlay", label: tr("Nakładka"), icon: Smartphone },
  { to: "/widget", label: tr("Widżety"), icon: LayoutGrid },
  { to: "/sources", label: tr("Źródła"), icon: Rss },
  { to: "/settings", label: tr("Ustawienia"), icon: Settings },
] as const;

export function BottomNav() {
  return (
    <nav className="glass fixed bottom-3 left-1/2 z-40 flex w-[calc(100%-1.5rem)] max-w-[406px] -translate-x-1/2 justify-between rounded-[28px] px-2 py-1.5 shadow-soft">
      {ITEMS.map(({ to, label, icon: Icon }) => (
        <Link
          key={to}
          to={to}
          activeOptions={{ exact: true }}
          className="flex flex-1 flex-col items-center gap-0.5 rounded-[20px] py-1.5 text-[11px] font-medium text-muted-foreground transition-colors data-[status=active]:bg-accent data-[status=active]:text-accent-foreground"
        >
          <Icon className="size-5" />
          {tr(label)}
        </Link>
      ))}
    </nav>
  );
}

export function MobileShell({ children, nav = true }: { children: React.ReactNode; nav?: boolean }) {
  return (
    <div className="mx-auto min-h-dvh w-full max-w-[430px] bg-background pb-28">
      {children}
      {nav && <BottomNav />}
    </div>
  );
}
