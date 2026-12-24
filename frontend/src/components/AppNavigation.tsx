import { useState } from "react";
import type { LucideIcon } from "lucide-react";
import { PanelLeftClose, PanelLeftOpen } from "lucide-react";

interface NavigationItem {
  id: string;
  label: string;
  icon: LucideIcon;
}

interface AppNavigationProps {
  items: NavigationItem[];
  activeTab: string;
  onSelect: (id: string) => void;
}

export default function AppNavigation({
  items,
  activeTab,
  onSelect,
}: AppNavigationProps) {
  const [collapsed, setCollapsed] = useState(false);

  return (
    <>
      <aside
        className={`sticky top-20 hidden h-[calc(100vh-6rem)] shrink-0 self-start overflow-hidden rounded-2xl border border-slate-800 bg-slate-900/80 transition-all duration-300 ease-in-out lg:flex lg:flex-col ${
          collapsed ? "w-[68px]" : "w-56"
        }`}
      >
        <div className="flex items-center justify-between border-b border-slate-800 p-3">
          {!collapsed && (
            <span className="text-xs font-bold uppercase tracking-widest text-slate-400">
              Navigation
            </span>
          )}
          <button
            type="button"
            onClick={() => setCollapsed((value) => !value)}
            title={collapsed ? "Expand sidebar" : "Collapse sidebar"}
            aria-label={collapsed ? "Expand sidebar" : "Collapse sidebar"}
            className="rounded-lg p-2 text-slate-400 transition hover:bg-slate-800 hover:text-white"
          >
            {collapsed ? <PanelLeftOpen size={18} /> : <PanelLeftClose size={18} />}
          </button>
        </div>

        <nav className="flex-1 space-y-1 p-2">
          {items.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;

            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelect(item.id)}
                title={collapsed ? item.label : undefined}
                aria-current={active ? "page" : undefined}
                className={`flex w-full items-center gap-3 rounded-xl px-3 py-3 text-left text-sm font-semibold transition-all duration-200 ${
                  active
                    ? "bg-emerald-400/10 text-emerald-300 ring-1 ring-emerald-400/20"
                    : "text-slate-400 hover:bg-slate-800 hover:text-white"
                } ${collapsed ? "justify-center px-2" : ""}`}
              >
                <Icon size={19} className="shrink-0" />
                {!collapsed && (
                  <span className="truncate">{item.label}</span>
                )}
                {!collapsed && active && (
                  <span className="ml-auto h-1.5 w-1.5 rounded-full bg-emerald-400" />
                )}
              </button>
            );
          })}
        </nav>

        {!collapsed && (
          <div className="border-t border-slate-800 p-3 text-[10px] text-slate-500">
            KRIKBUZZ LIVE · CRICKET CENTRE
          </div>
        )}
      </aside>

      <nav className="fixed inset-x-0 bottom-0 z-50 border-t border-slate-700 bg-[#080d18]/95 px-1 pb-[max(env(safe-area-inset-bottom),8px)] pt-2 backdrop-blur-xl lg:hidden">
        <div className="mx-auto flex max-w-xl items-stretch justify-around gap-1">
          {items.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;

            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelect(item.id)}
                aria-current={active ? "page" : undefined}
                className={`flex min-w-0 flex-1 flex-col items-center justify-center gap-1 rounded-lg px-1 py-2 transition ${
                  active
                    ? "bg-emerald-400/10 text-emerald-300"
                    : "text-slate-500 active:bg-slate-800"
                }`}
              >
                <Icon size={19} />
                <span className="max-w-full truncate text-[9px] font-semibold">
                  {item.label}
                </span>
              </button>
            );
          })}
        </div>
      </nav>
    </>
  );
}
