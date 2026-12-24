import { useEffect, useMemo, useState } from "react";
import { ChevronDown, ChevronUp, Clock3, RefreshCw, Search } from "lucide-react";
import { getMatchHistory } from "../services/api";
import type { Match } from "../types";

interface MatchHistoryProps {
  selectedMatch: string;
  onSelectMatch: (id: string) => void;
}

export default function MatchHistory({
  selectedMatch,
  onSelectMatch,
}: MatchHistoryProps) {
  const [matches, setMatches] = useState<Match[]>([]);
  const [format, setFormat] = useState("");
  const [status, setStatus] = useState("");
  const [team, setTeam] = useState("");
  const [series, setSeries] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [applied, setApplied] = useState({
    format: "",
    status: "",
    team: "",
    series: "",
    from: "",
    to: "",
  });
  const [showAll, setShowAll] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  async function loadHistory() {
    try {
      setLoading(true);
      setError("");
      const data = await getMatchHistory(applied);
      setMatches(data);
    } catch {
      setError("Unable to load match history. Please try again.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadHistory();
  }, [applied]);

  const visibleMatches = useMemo(
    () => (showAll ? matches : matches.slice(0, 5)),
    [matches, showAll]
  );

  function clearFilters() {
    setFormat("");
    setStatus("");
    setTeam("");
    setSeries("");
    setFrom("");
    setTo("");
    setApplied({
      format: "",
      status: "",
      team: "",
      series: "",
      from: "",
      to: "",
    });
    setShowAll(false);
  }

  function formatDate(value?: string | null) {
    if (!value) return "Date unavailable";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return "Date unavailable";
    return date.toLocaleDateString("en-IN", {
      day: "numeric",
      month: "short",
      year: "numeric",
    });
  }

  function statusStyle(value: string) {
    switch (value) {
      case "LIVE":
        return "bg-red-500/10 text-red-400";
      case "COMPLETED":
        return "bg-emerald-500/10 text-emerald-400";
      case "ABANDONED":
        return "bg-gray-500/10 text-gray-400";
      default:
        return "bg-blue-500/10 text-blue-400";
    }
  }

  return (
    <section className="mb-5 overflow-hidden rounded-2xl border border-white/10 bg-slate-900/70">
      <div className="flex items-center justify-between gap-3 border-b border-white/10 px-4 py-3">
        <div>
          <h2 className="text-sm font-bold text-white sm:text-base">
            Match Centre
          </h2>
          <p className="mt-0.5 text-xs text-slate-400">
            Browse previous and ongoing matches
          </p>
        </div>
        <button
          type="button"
          onClick={() => void loadHistory()}
          disabled={loading}
          className="rounded-lg border border-white/10 p-2 text-slate-300 transition hover:bg-white/10 disabled:opacity-50"
          aria-label="Refresh match history"
        >
          <RefreshCw size={16} className={loading ? "animate-spin" : ""} />
        </button>
      </div>

      <div className="space-y-3 p-3 sm:p-4">
        <form
          onSubmit={(event) => {
            event.preventDefault();
            setApplied({ format, status, team, series, from, to });
            setShowAll(false);
          }}
          className="space-y-3"
        >
          <div className="relative">
            <Search
              size={16}
              className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-500"
            />
            <input
              value={team}
              onChange={(event) => setTeam(event.target.value)}
              placeholder="Search team..."
              className="w-full rounded-xl border border-white/10 bg-slate-950 py-2.5 pl-9 pr-3 text-sm text-white outline-none placeholder:text-slate-500 focus:border-blue-500"
            />
          </div>

          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            <select
              value={format}
              onChange={(event) => setFormat(event.target.value)}
              className="min-w-0 rounded-lg border border-white/10 bg-slate-950 px-2 py-2 text-xs text-white outline-none"
            >
              <option value="">All formats</option>
              <option value="T20">T20</option>
              <option value="ODI">ODI</option>
              <option value="TEST">Test</option>
            </select>

            <select
              value={status}
              onChange={(event) => setStatus(event.target.value)}
              className="min-w-0 rounded-lg border border-white/10 bg-slate-950 px-2 py-2 text-xs text-white outline-none"
            >
              <option value="">All statuses</option>
              <option value="LIVE">Live</option>
              <option value="COMPLETED">Completed</option>
              <option value="SCHEDULED">Scheduled</option>
              <option value="ABANDONED">Abandoned</option>
            </select>

            <input
              type="date"
              value={from}
              onChange={(event) => setFrom(event.target.value)}
              aria-label="From date"
              className="min-w-0 rounded-lg border border-white/10 bg-slate-950 px-2 py-2 text-xs text-white outline-none"
            />

            <input
              type="date"
              value={to}
              onChange={(event) => setTo(event.target.value)}
              aria-label="To date"
              className="min-w-0 rounded-lg border border-white/10 bg-slate-950 px-2 py-2 text-xs text-white outline-none"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <input
              value={series}
              onChange={(event) => setSeries(event.target.value)}
              placeholder="Series name..."
              className="min-w-0 flex-1 rounded-lg border border-white/10 bg-slate-950 px-3 py-2 text-xs text-white outline-none placeholder:text-slate-500 focus:border-blue-500"
            />
            <button
              type="submit"
              className="rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-4 py-2 text-xs font-semibold text-emerald-300 transition hover:border-emerald-400/50 hover:bg-emerald-500/20 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-emerald-500/50"
            >
              Apply filters
            </button>
            <button
              type="button"
              onClick={clearFilters}
              className="rounded-lg border border-white/10 px-3 py-2 text-xs text-slate-300 hover:bg-white/10"
            >
              Clear
            </button>
          </div>
        </form>

        <div className="flex items-center justify-between border-t border-white/10 pt-3">
          <span className="text-xs font-medium text-slate-400">
            {matches.length} match{matches.length === 1 ? "" : "es"} found
          </span>
          <span className="text-xs text-slate-500">
            Latest match history
          </span>
        </div>

        {loading && (
          <p className="py-5 text-center text-sm text-slate-400">
            Loading matches...
          </p>
        )}

        {!loading && error && (
          <p className="py-5 text-center text-sm text-red-400">{error}</p>
        )}

        {!loading && !error && matches.length === 0 && (
          <p className="py-6 text-center text-sm text-slate-400">
            No matches found for these filters.
          </p>
        )}

        {!loading && !error && (
          <div className="space-y-2">
            {visibleMatches.map((match) => (
              <button
                type="button"
                key={match.id}
                onClick={() => onSelectMatch(match.id)}
                className={`w-full rounded-xl border p-3 text-left transition ${
                  selectedMatch === match.id
                    ? "border-blue-500/60 bg-blue-500/10"
                    : "border-white/10 bg-slate-950/60 hover:border-white/20 hover:bg-slate-800/70"
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="truncate text-sm font-semibold text-white">
                    {match.team1} <span className="text-slate-500">vs</span>{" "}
                    {match.team2}
                  </span>
                  <span
                    className={`shrink-0 rounded-full px-2 py-1 text-[10px] font-bold ${
                      statusStyle(match.status)
                    }`}
                  >
                    {match.status}
                  </span>
                </div>

                <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-slate-400">
                  <span>{match.format || "Cricket"}</span>
                  {match.overs_per_innings && (
                    <span>{match.overs_per_innings} overs</span>
                  )}
                  <span className="inline-flex items-center gap-1">
                    <Clock3 size={11} />
                    {formatDate(
                      match.completed_at ||
                      match.scheduled_at ||
                      match.created_at
                    )}
                  </span>
                </div>

                {(match.series_name || match.venue) && (
                  <p className="mt-1 truncate text-[11px] text-slate-500">
                    {[match.series_name, match.venue]
                      .filter(Boolean)
                      .join(" · ")}
                  </p>
                )}

                {match.result && (
                  <p className="mt-2 text-xs font-medium text-emerald-400">
                    {match.result}
                  </p>
                )}
              </button>
            ))}
          </div>
        )}

        {!loading && !error && matches.length > 5 && (
          <button
            type="button"
            onClick={() => setShowAll((value) => !value)}
            className="flex w-full items-center justify-center gap-2 rounded-lg border border-white/10 py-2.5 text-xs font-semibold text-slate-300 transition hover:bg-white/5"
          >
            {showAll ? (
              <>
                See less <ChevronUp size={14} />
              </>
            ) : (
              <>
                See all {matches.length} matches <ChevronDown size={14} />
              </>
            )}
          </button>
        )}
      </div>
    </section>
  );
}

