
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  Activity, Radio, RefreshCw, Trophy, CircleDot, Wifi,
  MessageCircle, Sparkles, Target, LogIn, LogOut, Send,
  ChevronLeft, ChevronRight, ShieldCheck, UserRound, BarChart3
} from "lucide-react";

import type { Match, Ball, User } from "./types";
import MatchHistory from "./components/MatchHistory";
import AppNavigation from "./components/AppNavigation";

import {
  apiRequest,
  getMatches,
  getBalls,
  getScorecard,
  getPredictionContext,
  submitPrediction,
  getLeaderboard,
  getChatMessages,
  sendChatMessage,
  askMatch,
  getMyPredictions,
} from "./services/api";

import type {
  ScorecardResponse,
  PredictionContext,
  LeaderboardEntry,
  ChatMessage,
  PredictionResult,
} from "./services/api";

type Tab =
  | "live"
  | "scorecard"
  | "overs"
  | "predictions"
  | "leaderboard"
  | "chat"
  | "ask";

const tabs: { id: Tab; label: string; icon: typeof Activity }[] = [
  { id: "live", label: "Live", icon: Radio },
  { id: "scorecard", label: "Scorecard", icon: BarChart3 },
  { id: "overs", label: "Overs", icon: CircleDot },
  { id: "predictions", label: "Predict", icon: Target },
  { id: "leaderboard", label: "Rankings", icon: Trophy },
  { id: "chat", label: "Chat", icon: MessageCircle },
  { id: "ask", label: "Ask AI", icon: Sparkles },
];

function formatOvers(balls: number) {
  return `${Math.floor(balls / 6)}.${balls % 6}`;
}

function getBallLabel(ball: Ball) {
  if (ball.wicket) return "W";
  if (ball.extraType === "WIDE") {
    return ball.totalRuns === 1 ? "Wd" : `${ball.totalRuns}Wd`;
  }
  if (ball.extraType === "NO_BALL") return `${ball.totalRuns}Nb`;
  if (ball.totalRuns === 0) return "·";
  return String(ball.totalRuns);
}

function getBallColor(ball: Ball) {
  if (ball.wicket) return "bg-red-500";
  if (ball.totalRuns === 6) return "bg-purple-500";
  if (ball.totalRuns === 4) return "bg-emerald-500";
  if (ball.totalRuns > 0) return "bg-slate-600";
  return "bg-slate-800";
}

function App() {
  const [matches, setMatches] = useState<Match[]>([]);
  const [selectedMatch, setSelectedMatch] = useState("");
  const [balls, setBalls] = useState<Ball[]>([]);
  const [scorecard, setScorecard] = useState<ScorecardResponse | null>(null);
  const [predictionContext, setPredictionContext] =
    useState<PredictionContext | null>(null);
  const [myPredictions, setMyPredictions] = useState<PredictionResult[]>([]);
  const [leaderboard, setLeaderboard] = useState<LeaderboardEntry[]>([]);
  const [chatMessages, setChatMessages] = useState<ChatMessage[]>([]);

  const [tab, setTab] = useState<Tab>("live");
  const [selectedScorecardInnings, setSelectedScorecardInnings] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");
  const [wsStatus, setWsStatus] = useState("connecting");

  const [user, setUser] = useState<User | null>(() => {
    try {
      const saved = localStorage.getItem("krikbuzz_user");
      return saved ? JSON.parse(saved) as User : null;
    } catch {
      return null;
    }
  });

  const [token, setToken] = useState(
    () => localStorage.getItem("krikbuzz_token") || ""
  );

  const [authOpen, setAuthOpen] = useState(false);
  const [authMode, setAuthMode] = useState<"login" | "signup">("login");
  const [authName, setAuthName] = useState("");
  const [authEmail, setAuthEmail] = useState("");
  const [authPassword, setAuthPassword] = useState("");
  const [authError, setAuthError] = useState("");
  const [authBusy, setAuthBusy] = useState(false);

  const [predictionBucket, setPredictionBucket] =
    useState<"0-5" | "6-10" | "11+">("6-10");
  const [predictionMessage, setPredictionMessage] = useState("");
  const [predictionBusy, setPredictionBusy] = useState(false);

  const [chatText, setChatText] = useState("");
  const [chatError, setChatError] = useState("");
  const [chatBusy, setChatBusy] = useState(false);

  const [question, setQuestion] = useState("");
  const [answer, setAnswer] = useState("");
  const [askError, setAskError] = useState("");
  const [askBusy, setAskBusy] = useState(false);

  const pendingCommentaryRef = useRef(new Map<number, string>());
  const socketRef = useRef<WebSocket | null>(null);
  const reconnectTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const reconnectDelayRef = useRef(1000);
  const lastSeqRef = useRef(0);
  const chatEndRef = useRef<HTMLDivElement | null>(null);
  const scorecardTouchStartRef = useRef<number | null>(null);

  const currentInnings = useMemo(() => {
    if (!scorecard?.innings.length) return null;
    return scorecard.innings[scorecard.innings.length - 1];
  }, [scorecard]);
  const displayedScorecardInnings = useMemo(() => {
    const innings = scorecard?.innings ?? [];
    return innings.find((item) => item.innings === selectedScorecardInnings)
      ?? innings[innings.length - 1]
      ?? null;
  }, [scorecard, selectedScorecardInnings]);

  const displayedScorecardInningsIndex = (scorecard?.innings ?? []).findIndex(
    (item) => item.innings === displayedScorecardInnings?.innings
  );

  useEffect(() => {
    setSelectedScorecardInnings(null);
  }, [selectedMatch]);

  const currentInningsBalls = useMemo(
    () => balls.filter(
      (ball) => ball.innings === (currentInnings?.innings ?? 1)
    ),
    [balls, currentInnings]
  );

  const latestBalls = useMemo(
    () => currentInningsBalls.slice(-12).reverse(),
    [currentInningsBalls]
  );

  const currentOverBalls = useMemo(() => {
    if (!currentInningsBalls.length) return [];
    const last = currentInningsBalls[currentInningsBalls.length - 1];
    return currentInningsBalls.filter(
      (ball) => ball.overNumber === last.overNumber
    );
  }, [currentInningsBalls]);

  const match = matches.find((item) => item.id === selectedMatch);

  const currentBattingTeam = useMemo(() => {
    if (!match) return "India";
    return currentInnings && currentInnings.innings % 2 === 0
      ? match.team2
      : match.team1;
  }, [match, currentInnings]);

  const currentBowlingTeam = useMemo(() => {
    if (!match) return "Australia";
    return currentInnings && currentInnings.innings % 2 === 0
      ? match.team1
      : match.team2;
  }, [match, currentInnings]);

  const latestBall = currentInningsBalls[currentInningsBalls.length - 1];

  const refreshMatchData = useCallback(async (matchId: string) => {
    const [newBalls, newScorecard, newContext, newLeaderboard, newChat, newPredictions] =
      await Promise.all([
        getBalls(matchId, 0),
        getScorecard(matchId),
        getPredictionContext(matchId),
        getLeaderboard(matchId),
        getChatMessages(matchId),
        token ? getMyPredictions(matchId, token) : Promise.resolve([]),
      ]);

    setBalls(newBalls);
    setScorecard(newScorecard);
    setPredictionContext(newContext);
    setLeaderboard(newLeaderboard);
    setChatMessages(newChat);
    setMyPredictions(newPredictions);

    lastSeqRef.current = newBalls.reduce(
      (highest, ball) => Math.max(highest, ball.seq),
      0
    );
  }, [token]);

  // Load available matches.
  useEffect(() => {
    let active = true;

    async function loadMatches() {
      try {
        const result = await getMatches();
        if (!active) return;

        setMatches(result);

        if (
          result.length &&
          (!selectedMatch || !result.some((item) => item.id === selectedMatch))
        ) {
          const liveMatch = result.find((item) => item.status === "LIVE");
          setSelectedMatch(liveMatch?.id ?? result[0].id);
        }
      } catch (err) {
        if (active) {
          setError(err instanceof Error ? err.message : "Could not load matches.");
        }
      }
    }

    loadMatches();
    const interval = setInterval(loadMatches, 10000);

    return () => {
      active = false;
      clearInterval(interval);
    };
  }, [selectedMatch]);

  // Initial match data load.
  useEffect(() => {
    let active = true;

    async function load() {
      setLoading(true);
      setError("");

      try {
        await refreshMatchData(selectedMatch);
      } catch (err) {
        if (active) {
          setError(err instanceof Error ? err.message : "Unable to load match data.");
        }
      } finally {
        if (active) setLoading(false);
      }
    }

    load();

    return () => {
      active = false;
    };
  }, [selectedMatch, refreshMatchData]);

  // Automatically refresh scorecard, prediction context,
  // leaderboard and personal prediction results.
  useEffect(() => {
    let active = true;

    const refreshLiveStats = async () => {
      try {
        const [newScorecard, newContext, newLeaderboard, newPredictions] =
          await Promise.all([
            getScorecard(selectedMatch),
            getPredictionContext(selectedMatch),
            getLeaderboard(selectedMatch),
            token
              ? getMyPredictions(selectedMatch, token)
              : Promise.resolve([]),
          ]);

        if (!active) return;

        setScorecard(newScorecard);
        setPredictionContext(newContext);
        setLeaderboard(newLeaderboard);
        setMyPredictions(newPredictions);
      } catch (err) {
        console.error("Live statistics refresh failed:", err);
      }
    };

    refreshLiveStats();

    const interval = setInterval(refreshLiveStats, 4000);

    return () => {
      active = false;
      clearInterval(interval);
    };
  }, [selectedMatch, token]);

  // WebSocket: live balls, commentary, chat and reconnect replay.
  useEffect(() => {
    let active = true;

    function connect() {
      if (!active) return;

      const protocol =
        window.location.protocol === "https:" ? "wss:" : "ws:";

      const wsBase = (
        import.meta.env.VITE_WS_BASE_URL ||
        `${protocol}//${window.location.host}`
      ).replace(/\/$/, "");

      const url =
        `${wsBase}/ws?matchId=${encodeURIComponent(selectedMatch)}&since=${lastSeqRef.current}`;

      const socket = new WebSocket(url);
      socketRef.current = socket;

      socket.onopen = () => {
        if (!active) return;
        setWsStatus("connected");
        reconnectDelayRef.current = 1000;
      };

      socket.onmessage = (event) => {
        if (!active) return;

        try {
          const data = JSON.parse(event.data);

          if (data.type === "ball") {
            const incoming = data as Ball & { type: string };

            if (typeof incoming.seq === "number") {
              lastSeqRef.current = Math.max(
                lastSeqRef.current,
                incoming.seq
              );
            }

            setBalls((previous) => {
              if (previous.some((ball) => ball.seq === incoming.seq)) {
                return previous;
              }

              const commentary =
                pendingCommentaryRef.current.get(incoming.seq);

              if (commentary) {
                pendingCommentaryRef.current.delete(incoming.seq);
              }

              return [
                ...previous,
                {
                  ...incoming,
                  commentary: incoming.commentary || commentary || null,
                },
              ].sort((a, b) => a.seq - b.seq);
            });
          }

          if (data.type === "commentary") {
            const seq = Number(data.seq);
            const commentary = String(data.commentary || "");

            setBalls((previous) => {
              const exists = previous.some((ball) => ball.seq === seq);

              if (!exists) {
                pendingCommentaryRef.current.set(seq, commentary);
                return previous;
              }

              return previous.map((ball) =>
                ball.seq === seq ? { ...ball, commentary } : ball
              );
            });
          }

          if (data.type === "chat") {
            setChatMessages((previous) => {
              if (previous.some((message) => message.id === data.id)) {
                return previous;
              }
              return [...previous, data as ChatMessage].slice(-100);
            });
          }
        } catch {
          // Ignore malformed WebSocket messages.
        }
      };

      socket.onclose = () => {
        if (!active) return;

        setWsStatus("disconnected");

        const delay = reconnectDelayRef.current;
        reconnectDelayRef.current = Math.min(delay * 2, 10000);

        reconnectTimerRef.current = setTimeout(connect, delay);
      };

      socket.onerror = () => socket.close();
    }

    connect();

    return () => {
      active = false;

      if (reconnectTimerRef.current) {
        clearTimeout(reconnectTimerRef.current);
      }

      socketRef.current?.close();
      socketRef.current = null;
    };
  }, [selectedMatch]);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [chatMessages]);

  async function handleRefresh() {
    setRefreshing(true);

    try {
      await refreshMatchData(selectedMatch);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Refresh failed.");
    } finally {
      setRefreshing(false);
    }
  }

  async function handleAuthSubmit(event: React.FormEvent) {
    event.preventDefault();
    setAuthBusy(true);
    setAuthError("");

    try {
      const endpoint = authMode === "login"
        ? "/auth/login"
        : "/auth/signup";

      const payload = authMode === "login"
        ? { email: authEmail, password: authPassword }
        : { name: authName, email: authEmail, password: authPassword };

      const result = await apiRequest<{
        token: string;
        user: User;
      }>(endpoint, {
        method: "POST",
        body: JSON.stringify(payload),
      });

      setToken(result.token);
      setUser(result.user);

      localStorage.setItem("krikbuzz_token", result.token);
      localStorage.setItem("krikbuzz_user", JSON.stringify(result.user));

      setAuthOpen(false);
      setAuthPassword("");
      setAuthError("");
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : "Authentication failed.");
    } finally {
      setAuthBusy(false);
    }
  }

  function handleLogout() {
    localStorage.removeItem("krikbuzz_token");
    localStorage.removeItem("krikbuzz_user");
    setToken("");
    setUser(null);
    setPredictionMessage("");
    setMyPredictions([]);
  }

  async function handlePrediction(event: React.FormEvent) {
    event.preventDefault();
    setPredictionMessage("");

    if (!user || !token) {
      setAuthOpen(true);
      setPredictionMessage("Please log in to make a prediction.");
      return;
    }

    if (
      !predictionContext?.available ||
      predictionContext.innings == null ||
      predictionContext.over == null
    ) {
      setPredictionMessage(
        "There is no open over available for predictions right now."
      );
      return;
    }

    setPredictionBusy(true);

    try {
      await submitPrediction(
        selectedMatch,
        predictionContext.innings,
        predictionContext.over,
        predictionBucket,
        token
      );

      const updatedPredictions = await getMyPredictions(
        selectedMatch,
        token
      );

      setMyPredictions(updatedPredictions);
      setPredictionMessage("Prediction submitted successfully!");
    } catch (err) {
      setPredictionMessage(
        err instanceof Error ? err.message : "Prediction failed."
      );
    } finally {
      setPredictionBusy(false);
    }
  }

  async function handleChatSubmit(event: React.FormEvent) {
    event.preventDefault();
    setChatError("");

    if (!user || !token) {
      setAuthOpen(true);
      return;
    }

    const text = chatText.trim();
    if (!text) return;

    setChatBusy(true);

    try {
      const message = await sendChatMessage(selectedMatch, text, token);

      setChatMessages((previous) => {
        if (previous.some((item) => item.id === message.id)) {
          return previous;
        }
        return [...previous, message].slice(-100);
      });

      setChatText("");
    } catch (err) {
      setChatError(err instanceof Error ? err.message : "Message could not be sent.");
    } finally {
      setChatBusy(false);
    }
  }

  async function handleAskSubmit(event: React.FormEvent) {
    event.preventDefault();
    setAskError("");
    setAnswer("");

    if (!user || !token) {
      setAuthOpen(true);
      return;
    }

    if (!question.trim()) return;

    setAskBusy(true);

    try {
      const result = await askMatch(
        selectedMatch,
        question.trim(),
        token
      );
      setAnswer(result.answer);
    } catch (err) {
      setAskError(err instanceof Error ? err.message : "Could not answer your question.");
    } finally {
      setAskBusy(false);
    }
  }

  return (
    <div className="min-h-screen bg-[#080d18] text-slate-100">
      <header className="sticky top-0 z-40 border-b border-slate-800 bg-[#080d18]/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3">
          <div className="flex items-center gap-2">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-emerald-500 text-slate-950">
              <Activity size={21} strokeWidth={2.8} />
            </div>
            <div>
              <div className="text-lg font-black tracking-tight">
                Krik<span className="text-emerald-400">buzz</span>
              </div>
              <div className="text-[10px] font-semibold uppercase tracking-[0.2em] text-slate-500">
                Cricket, live.
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <div className="hidden items-center gap-1.5 rounded-full border border-slate-700 px-2.5 py-1.5 text-xs sm:flex">
              <span className={`h-2 w-2 rounded-full ${wsStatus === "connected" ? "bg-emerald-400" : "bg-amber-400"}`} />
              {wsStatus === "connected" ? "Live connection" : "Reconnecting"}
            </div>

            {user ? (
              <button
                onClick={handleLogout}
                className="flex items-center gap-2 rounded-lg border border-slate-700 px-3 py-2 text-xs font-semibold hover:bg-slate-800"
              >
                <UserRound size={15} />
                <span className="max-w-20 truncate">{user.name}</span>
                <LogOut size={14} />
              </button>
            ) : (
              <button
                onClick={() => setAuthOpen(true)}
                className="flex items-center gap-2 rounded-lg bg-emerald-400 px-3 py-2 text-xs font-bold text-slate-950 hover:bg-emerald-300"
              >
                <LogIn size={15} />
                Sign in
              </button>
            )}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-3 pb-10 pt-3 sm:px-5 sm:pt-5">
        <div className="grid grid-cols-1 items-start gap-4 lg:grid-cols-[auto_minmax(0,1fr)] lg:gap-5">
          <AppNavigation items={tabs} activeTab={tab} onSelect={(id) => setTab(id as Tab)} />
          <div className="min-w-0 pb-20 lg:pb-0">
        <MatchHistory
          selectedMatch={selectedMatch}
          onSelectMatch={(id) => {
            setSelectedMatch(id);
            setTab("live");
          }}
        />
        <div className="mb-3 flex items-center justify-between gap-3">
          <div className="min-w-0">
            <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-emerald-400">
              <Radio size={13} />
              Match centre
            </div>
            <div className="mt-1 truncate text-sm text-slate-400">
              {match ? `${match.team1} vs ${match.team2}` : "Loading match..."}
            </div>
          </div>

          <div className="flex items-center gap-2">
            <select
              value={selectedMatch}
              onChange={(event) => setSelectedMatch(event.target.value)}
              className="max-w-32 rounded-lg border border-slate-700 bg-slate-900 px-2 py-2 text-xs outline-none focus:border-emerald-400 sm:max-w-none"
            >
              {matches.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.team1} vs {item.team2}
                </option>
              ))}
            </select>

            <button
              onClick={handleRefresh}
              disabled={refreshing}
              title="Refresh match"
              className="rounded-lg border border-slate-700 p-2 text-slate-300 hover:bg-slate-800 disabled:opacity-50"
            >
              <RefreshCw size={16} className={refreshing ? "animate-spin" : ""} />
            </button>
          </div>
        </div>

        {error && (
          <div className="mb-3 rounded-xl border border-red-500/30 bg-red-500/10 px-3 py-2 text-sm text-red-300">
            {error}
          </div>
        )}

        {/* Compact live scoreboard */}
        <section className="overflow-hidden rounded-2xl border border-slate-700 bg-gradient-to-br from-[#17263a] to-[#101827] shadow-xl">
          <div className="flex items-center justify-between border-b border-white/10 px-4 py-2.5">
            <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-slate-300">
              <span className="h-2 w-2 animate-pulse rounded-full bg-red-500" />
              {match?.status === "LIVE" ? "Live match" : match?.status || "Match centre"}
            </div>
            <div className="flex items-center gap-1 text-[11px] text-slate-400">
              <Wifi size={12} />
              {wsStatus === "connected" ? "Connected" : "Reconnecting"}
            </div>
          </div>

          <div className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-3 px-3 py-3 sm:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] sm:gap-2 sm:px-6 sm:py-5">
            <div>
              <div className="text-xs font-semibold text-slate-300 sm:text-sm">
                {currentBattingTeam}
              </div>
              <div className="mt-1 whitespace-nowrap text-[clamp(1.8rem,8vw,2.5rem)] font-black tracking-tight tabular-nums">
                {loading ? "—" : `${currentInnings?.runs ?? 0}/${currentInnings?.wickets ?? 0}`}
              </div>
              <div className="mt-1 text-xs text-slate-400">
                {currentInnings?.overs ?? "0.0"} overs
              </div>
            </div>

            <div className="hidden text-center sm:block">
              <div className="text-[10px] font-bold uppercase tracking-[0.25em] text-slate-500">
                VS
              </div>
              <div className="my-2 h-px w-8 bg-slate-600" />
              <div className="text-[10px] text-slate-500">
                Innings {currentInnings?.innings ?? 1}
              </div>
            </div>

            <div className="text-right">
              <div className="text-xs font-semibold text-slate-300 sm:text-sm">
                {currentBowlingTeam}
              </div>
              <div className="mt-1 text-xl font-bold text-slate-200 sm:text-2xl">
                {currentInnings?.runRate?.toFixed(2) ?? "0.00"}
              </div>
              <div className="mt-1 text-xs text-slate-400">Run rate</div>
            </div>
          </div>

          <div className="grid grid-cols-3 border-t border-white/10 bg-black/15">
            <div className="px-2 py-2.5 text-center">
              <div className="text-base font-bold">{currentInnings?.legalBalls ?? 0}</div>
              <div className="text-[10px] uppercase tracking-wider text-slate-500">Legal balls</div>
            </div>
            <div className="border-x border-white/10 px-2 py-2.5 text-center">
              <div className="text-base font-bold">{currentInnings?.extras ?? 0}</div>
              <div className="text-[10px] uppercase tracking-wider text-slate-500">Extras</div>
            </div>
            <div className="px-2 py-2.5 text-center">
              <div className="text-base font-bold">{currentInnings?.overs ?? "0.0"}</div>
              <div className="text-[10px] uppercase tracking-wider text-slate-500">Overs</div>
            </div>
          </div>

          <div className="border-t border-white/10 px-4 py-3">
            <div className="mb-2 flex items-center justify-between">
              <span className="text-[11px] font-bold uppercase tracking-wider text-slate-400">
                Current over
              </span>
              <span className="text-[11px] text-slate-500">
                {currentOverBalls.length
                  ? `Over ${(currentOverBalls[0].overNumber ?? 0) + 1}`
                  : "Waiting for delivery"}
              </span>
            </div>
            <div className="flex flex-wrap gap-2">
              {currentOverBalls.map((ball) => (
                <span
                  key={ball.seq}
                  title={ball.commentary || `${ball.batterRuns} runs`}
                  className={`flex h-8 min-w-8 items-center justify-center rounded-full px-2 text-xs font-black text-white ${getBallColor(ball)}`}
                >
                  {getBallLabel(ball)}
                </span>
              ))}
              {!currentOverBalls.length && (
                <span className="text-xs text-slate-500">No deliveries yet.</span>
              )}
            </div>
          </div>
        </section>


        <section className="mt-4">
          {tab === "live" && (
            <div className="space-y-4">
              <div className="grid gap-3 sm:grid-cols-2">
                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                  <div className="mb-3 flex items-center justify-between">
                    <h2 className="font-bold">Recent deliveries</h2>
                    <span className="text-[10px] uppercase tracking-wider text-slate-500">Latest first</span>
                  </div>
                  <div className="space-y-2">
                    {latestBalls.slice(0, 8).map((ball) => (
                      <div key={ball.seq} className="flex items-center gap-3 border-b border-slate-800 pb-2 last:border-0">
                        <span className={`flex h-7 min-w-7 items-center justify-center rounded-full px-1 text-xs font-black ${getBallColor(ball)}`}>
                          {getBallLabel(ball)}
                        </span>
                        <div className="min-w-0 flex-1">
                          <div className="truncate text-xs font-semibold">
                            {ball.batsman || "Batter"} vs {ball.bowler || "Bowler"}
                          </div>
                          <div className="truncate text-[11px] text-slate-500">
                            {ball.commentary || `${ball.totalRuns} run${ball.totalRuns === 1 ? "" : "s"}${ball.wicket ? ", wicket" : ""}`}
                          </div>
                        </div>
                        <span className="text-[10px] text-slate-500">
                          {formatOvers(ball.overNumber * 6 + Math.max(0, ball.ballNumber - 1))}
                        </span>
                      </div>
                    ))}
                    {!latestBalls.length && (
                      <p className="text-sm text-slate-500">Waiting for the first delivery...</p>
                    )}
                  </div>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                  <div className="mb-3 flex items-center gap-2">
                    <Sparkles size={16} className="text-emerald-400" />
                    <h2 className="font-bold">Latest commentary</h2>
                  </div>
                  {latestBall?.commentary ? (
                    <p className="text-sm leading-6 text-slate-300">
                      {latestBall.commentary}
                    </p>
                  ) : (
                    <p className="text-sm leading-6 text-slate-500">
                      AI commentary will appear here after a delivery.
                    </p>
                  )}
                  <div className="mt-4 border-t border-slate-800 pt-3 text-[11px] text-slate-500">
                    Commentary is generated from recorded delivery facts.
                  </div>
                </div>
              </div>

              <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                <div className="mb-3 flex items-center justify-between">
                  <h2 className="font-bold">Match summary</h2>
                  <button
                    onClick={() => setTab("scorecard")}
                    className="flex items-center gap-1 text-xs font-semibold text-emerald-400"
                  >
                    Full scorecard <ChevronRight size={14} />
                  </button>
                </div>
                <div className="space-y-2">
                  {scorecard?.innings.map((innings) => {
                    const battingTeam = innings.innings % 2 === 0
                      ? match?.team2
                      : match?.team1;

                    return (
                      <div key={innings.innings} className="flex items-center justify-between gap-3 rounded-lg bg-slate-800/60 px-3 py-2.5">
                        <div>
                          <div className="text-sm font-semibold">
                            {battingTeam || `Innings ${innings.innings}`}
                          </div>
                          <div className="text-[11px] text-slate-500">
                            Innings {innings.innings} · {innings.overs} overs
                          </div>
                        </div>
                        <div className="text-right">
                          <div className="font-bold">
                            {innings.runs}/{innings.wickets}
                          </div>
                          <div className="text-[11px] text-slate-500">
                            RR {innings.runRate.toFixed(2)}
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>
          )}

          {tab === "scorecard" && (
            <div
              className="space-y-4 touch-pan-y"
              onTouchStart={(event) => {
                scorecardTouchStartRef.current = event.touches[0]?.clientX ?? null;
              }}
              onTouchEnd={(event) => {
                const startX = scorecardTouchStartRef.current;
                const endX = event.changedTouches[0]?.clientX;
                scorecardTouchStartRef.current = null;
                if (startX === null || endX === undefined) return;
                const deltaX = endX - startX;
                if (Math.abs(deltaX) < 55) return;
                const nextIndex = displayedScorecardInningsIndex + (deltaX < 0 ? 1 : -1);
                const nextInnings = scorecard?.innings[nextIndex];
                if (nextInnings) setSelectedScorecardInnings(nextInnings.innings);
              }}
            >
              {!scorecard?.innings.length && (
                <p className="rounded-xl border border-slate-800 p-4 text-sm text-slate-400">
                  Scorecard is not available yet.
                </p>
              )}

              {!!scorecard?.innings.length && (
                <div className="rounded-xl border border-slate-800 bg-slate-900/70 p-3">
                  <div className="mb-3 flex items-center justify-between">
                    <div>
                      <p className="text-[10px] font-semibold uppercase tracking-widest text-slate-500">Innings scorecard</p>
                      <p className="text-xs text-slate-400">Swipe or select a team</p>
                    </div>
                    <div className="flex items-center gap-1">
                      <button type="button" aria-label="Previous innings" disabled={displayedScorecardInningsIndex <= 0}
                        onClick={() => setSelectedScorecardInnings(scorecard!.innings[displayedScorecardInningsIndex - 1].innings)}
                        className="rounded-lg border border-slate-700 p-2 text-slate-300 transition hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-30">
                        <ChevronLeft size={16} />
                      </button>
                      <button type="button" aria-label="Next innings" disabled={displayedScorecardInningsIndex >= scorecard!.innings.length - 1}
                        onClick={() => setSelectedScorecardInnings(scorecard!.innings[displayedScorecardInningsIndex + 1].innings)}
                        className="rounded-lg border border-slate-700 p-2 text-slate-300 transition hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-30">
                        <ChevronRight size={16} />
                      </button>
                    </div>
                  </div>
                  <div className="flex gap-2 overflow-x-auto pb-1">
                    {scorecard!.innings.map((item) => {
                      const teamName = item.innings % 2 === 0 ? match?.team2 : match?.team1;
                      const active = item.innings === displayedScorecardInnings?.innings;
                      return (
                        <button key={item.innings} type="button" onClick={() => setSelectedScorecardInnings(item.innings)}
                          className={`min-w-[112px] shrink-0 rounded-lg border px-3 py-2.5 text-left transition ${active ? "border-emerald-500/60 bg-emerald-500/10 text-emerald-300 shadow-sm" : "border-slate-800 bg-slate-950/60 text-slate-400 hover:border-slate-600 hover:bg-slate-800"}`}>
                          <span className="block truncate text-xs font-semibold">{teamName || "Team"}</span>
                          <span className="mt-1 block text-[10px] opacity-70">Innings {item.innings}</span>
                          <span className="mt-1 block whitespace-nowrap text-sm font-black tabular-nums">{item.runs}/{item.wickets}</span>
                        </button>
                      );
                    })}
                  </div>
                  <p className="mt-2 text-center text-[10px] text-slate-500">Swipe left or right to switch innings</p>
                </div>
              )}

              {scorecard?.innings.filter((innings) => innings.innings === displayedScorecardInnings?.innings).map((innings) => {
                const battingTeam = innings.innings % 2 === 0
                  ? match?.team2
                  : match?.team1;

                return (
                  <div key={innings.innings} className="overflow-hidden rounded-xl border border-slate-800 bg-slate-900/70">
                    <div className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-2 border-b border-slate-800 px-3 py-3 sm:px-4">
                      <div className="min-w-0">
                        <h2 className="truncate text-sm font-bold sm:text-base">{battingTeam || "Team"}</h2>
                        <p className="text-xs text-slate-500">
                          Innings {innings.innings}
                        </p>
                      </div>
                      <div className="text-right">
                        <div className="whitespace-nowrap text-xl font-black tabular-nums sm:text-2xl">
                          {innings.runs}/{innings.wickets}
                        </div>
                        <div className="text-xs text-slate-400">
                          {innings.overs} overs · RR {innings.runRate.toFixed(2)}
                        </div>
                      </div>
                    </div>

                    <div className="overflow-x-auto">
                      <table className="w-full min-w-0 table-fixed text-left text-[clamp(0.625rem,1.8vw,0.75rem)] tabular-nums">
                        <thead className="bg-slate-800/70 text-[10px] uppercase tracking-wider text-slate-400">
                          <tr>
                            <th className="w-[34%] px-1 py-2 sm:px-3">Batter</th>
                            <th className="px-0.5 py-2 text-right whitespace-nowrap sm:px-2">R</th>
                            <th className="px-0.5 py-2 text-right whitespace-nowrap sm:px-2">B</th>
                            <th className="px-0.5 py-2 text-right whitespace-nowrap sm:px-2">4s</th>
                            <th className="px-0.5 py-2 text-right whitespace-nowrap sm:px-2">6s</th>
                            <th className="px-1 py-2 text-right whitespace-nowrap sm:px-3">SR</th>
                          </tr>
                        </thead>
                        <tbody>
                          {innings.batting.map((player, index) => (
                            <tr key={`${player.batter}-${index}`} className="border-t border-slate-800">
                              <td className="w-[34%] max-w-0 truncate px-1 py-2.5 font-semibold text-slate-200 sm:px-3">
                                {player.batter}
                              </td>
                              <td className="whitespace-nowrap px-0.5 py-2.5 text-right font-bold sm:px-2">{player.runs}</td>
                              <td className="whitespace-nowrap px-0.5 py-2.5 text-right text-slate-400 sm:px-2">{player.balls}</td>
                              <td className="whitespace-nowrap px-0.5 py-2.5 text-right text-slate-400 sm:px-2">{player.fours}</td>
                              <td className="whitespace-nowrap px-0.5 py-2.5 text-right text-slate-400 sm:px-2">{player.sixes}</td>
                              <td className="whitespace-nowrap px-1 py-2.5 text-right text-slate-400 sm:px-3">
                                {player.strikeRate.toFixed(1)}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>

                    <div className="border-t border-slate-800 px-4 py-2 text-xs text-slate-400">
                      Extras: <span className="font-semibold text-slate-200">{innings.extras}</span>
                    </div>

                    <div className="overflow-x-auto border-t border-slate-800">
                      <table className="w-full min-w-0 table-fixed text-left text-[clamp(0.625rem,1.8vw,0.75rem)] tabular-nums">
                        <thead className="bg-slate-800/70 text-[10px] uppercase tracking-wider text-slate-400">
                          <tr>
                            <th className="w-[40%] px-1 py-2 sm:px-3">Bowler</th>
                            <th className="px-0.5 py-2 text-right whitespace-nowrap sm:px-2">O</th>
                            <th className="px-0.5 py-2 text-right whitespace-nowrap sm:px-2">R</th>
                            <th className="px-0.5 py-2 text-right whitespace-nowrap sm:px-2">W</th>
                            <th className="px-1 py-2 text-right whitespace-nowrap sm:px-3">Econ</th>
                          </tr>
                        </thead>
                        <tbody>
                          {innings.bowling.map((player, index) => (
                            <tr key={`${player.bowler}-${index}`} className="border-t border-slate-800">
                              <td className="w-[40%] max-w-0 truncate px-1 py-2.5 font-semibold sm:px-3">{player.bowler}</td>
                              <td className="whitespace-nowrap px-0.5 py-2.5 text-right text-slate-400 sm:px-2">{player.overs}</td>
                              <td className="whitespace-nowrap px-0.5 py-2.5 text-right sm:px-2">{player.runs}</td>
                              <td className="whitespace-nowrap px-0.5 py-2.5 text-right font-bold sm:px-2">{player.wickets}</td>
                              <td className="whitespace-nowrap px-1 py-2.5 text-right text-slate-400 sm:px-3">
                                {player.economy.toFixed(2)}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>
                );
              })}
            </div>
          )}

          {tab === "overs" && (
            <div className="space-y-3">
              {scorecard?.innings.map((innings) => {
                const battingTeam = innings.innings % 2 === 0
                  ? match?.team2
                  : match?.team1;

                return (
                  <div key={innings.innings} className="rounded-xl border border-slate-800 bg-slate-900/70 p-4">
                    <div className="mb-3 flex items-center justify-between">
                      <h2 className="font-bold">
                        {battingTeam} · Innings {innings.innings}
                      </h2>
                      <span className="text-sm font-bold">
                        {innings.runs}/{innings.wickets}
                      </span>
                    </div>
                    <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
                      {innings.overHistory.map((over) => (
                        <div key={over.over} className="rounded-lg bg-slate-800/70 p-3">
                          <div className="flex items-center justify-between">
                            <span className="text-xs font-bold">
                              Over {over.over + 1}
                            </span>
                            <span className="text-sm font-black">
                              {over.runs}/{over.wickets}
                            </span>
                          </div>
                          <div className="mt-1 text-[11px] text-slate-400">
                            {over.legalBalls} legal balls
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                );
              })}
            </div>
          )}

          {tab === "predictions" && (
            <div className="mx-auto max-w-xl rounded-xl border border-slate-800 bg-slate-900/70 p-4 sm:p-6">
              <div className="mb-4 flex items-center gap-2">
                <Target className="text-emerald-400" size={20} />
                <h2 className="text-lg font-bold">Predict the over</h2>
              </div>

              <p className="text-sm leading-6 text-slate-400">
                Predict the total runs scored in the next open over.
                Predictions lock when the over starts.
              </p>

              {predictionContext?.available ? (
                <div className="mt-4 rounded-lg bg-slate-800 px-3 py-3">
                  <div className="text-xs text-slate-400">Prediction target</div>
                  <div className="mt-1 font-bold">
                    Innings {predictionContext.innings} · Over {(predictionContext.over ?? 0) + 1}
                  </div>
                </div>
              ) : (
                <div className="mt-4 rounded-lg bg-amber-500/10 px-3 py-3 text-sm text-amber-300">
                  No open over is currently available for predictions.
                </div>
              )}

              <form onSubmit={handlePrediction} className="mt-5 space-y-3">
                <div className="grid grid-cols-3 gap-2">
                  {(["0-5", "6-10", "11+"] as const).map((bucket) => (
                    <button
                      type="button"
                      key={bucket}
                      onClick={() => setPredictionBucket(bucket)}
                      className={`rounded-xl border py-4 text-center text-sm font-black ${
                        predictionBucket === bucket
                          ? "border-emerald-400 bg-emerald-400/10 text-emerald-300"
                          : "border-slate-700 bg-slate-800 text-slate-300"
                      }`}
                    >
                      {bucket}
                    </button>
                  ))}
                </div>

                <button
                  disabled={predictionBusy || !predictionContext?.available}
                  className="w-full rounded-xl bg-emerald-400 py-3 font-bold text-slate-950 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  {predictionBusy ? "Submitting..." : "Submit prediction"}
                </button>
              </form>

              {predictionMessage && (
                <p className="mt-3 text-sm text-emerald-300">
                  {predictionMessage}
                </p>
              )}

              {/* Personal prediction history and results */}
              <div className="mt-6 border-t border-slate-800 pt-5">
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="font-bold">My prediction results</h3>
                  <span className="text-[10px] uppercase tracking-wider text-slate-500">
                    Live updates
                  </span>
                </div>

                {!token ? (
                  <p className="rounded-lg bg-slate-800/70 p-3 text-sm text-slate-400">
                    Sign in to view your prediction history.
                  </p>
                ) : myPredictions.length === 0 ? (
                  <p className="rounded-lg bg-slate-800/70 p-3 text-sm text-slate-400">
                    You haven't made any predictions yet.
                  </p>
                ) : (
                  <div className="space-y-3">
                    {myPredictions.slice(0, 5).map((prediction) => {
                      const completed =
                        prediction.overStatus === "COMPLETED";

                      const resultLabel = !completed
                        ? "Awaiting result"
                        : prediction.points === 10
                          ? "Exact hit"
                          : prediction.points === 3
                            ? "Close call"
                            : "Miss";

                      const resultColor = !completed
                        ? "text-amber-300 bg-amber-500/10"
                        : prediction.points === 10
                          ? "text-emerald-300 bg-emerald-500/10"
                          : prediction.points === 3
                            ? "text-sky-300 bg-sky-500/10"
                            : "text-red-300 bg-red-500/10";

                      return (
                        <div
                          key={prediction.id}
                          className="rounded-xl border border-slate-800 bg-slate-800/40 p-3"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <div>
                              <div className="text-sm font-bold">
                                Innings {prediction.innings} · Over{" "}
                                {prediction.over + 1}
                              </div>
                              <div className="mt-1 text-xs text-slate-400">
                                Your prediction:{" "}
                                <span className="font-bold text-slate-200">
                                  {prediction.predictedBucket} runs
                                </span>
                              </div>
                            </div>

                            <span
                              className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${resultColor}`}
                            >
                              {resultLabel}
                            </span>
                          </div>

                          {completed && (
                            <div className="mt-3 flex items-center justify-between border-t border-slate-700 pt-3">
                              <div>
                                <div className="text-[10px] uppercase tracking-wider text-slate-500">
                                  Actual result
                                </div>
                                <div className="mt-1 text-sm font-bold text-slate-200">
                                  {prediction.actualRuns} runs
                                  <span className="ml-1 text-xs font-normal text-slate-400">
                                    ({prediction.actualBucket})
                                  </span>
                                </div>
                              </div>

                              <div className="text-right">
                                <div className="text-[10px] uppercase tracking-wider text-slate-500">
                                  Points earned
                                </div>
                                <div className="mt-1 text-xl font-black text-emerald-300">
                                  +{prediction.points}
                                </div>
                              </div>
                            </div>
                          )}

                          {!completed && (
                            <div className="mt-2 text-[11px] text-slate-500">
                              Prediction locked · Waiting for the over to finish.
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>

              <div className="mt-5 border-t border-slate-800 pt-4 text-xs leading-5 text-slate-500">
                Scoring: 10 points for an exact prediction, 3 points for an adjacent bucket, and 0 otherwise.
              </div>
            </div>
          )}

          {tab === "leaderboard" && (
            <div className="overflow-hidden rounded-xl border border-slate-800 bg-slate-900/70">
              <div className="flex items-center justify-between border-b border-slate-800 px-4 py-3">
                <div className="flex items-center gap-2">
                  <Trophy size={18} className="text-amber-400" />
                  <h2 className="font-bold">Fan leaderboard</h2>
                </div>
                <span className="text-xs text-slate-500">
                  {leaderboard.length} fans
                </span>
              </div>

              {leaderboard.length ? (
                leaderboard.map((entry) => (
                  <div key={entry.userId} className="flex items-center gap-3 border-b border-slate-800 px-4 py-3 last:border-0">
                    <div className={`flex h-8 w-8 items-center justify-center rounded-full text-xs font-black ${
                      entry.rank === 1
                        ? "bg-amber-400 text-slate-950"
                        : "bg-slate-800 text-slate-300"
                    }`}>
                      {entry.rank}
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-sm font-semibold">{entry.name}</div>
                      <div className="text-[11px] text-slate-500">
                        {entry.predictions} predictions
                      </div>
                    </div>
                    <div className="text-right">
                      <div className="font-black text-emerald-300">{entry.points}</div>
                      <div className="text-[10px] text-slate-500">points</div>
                    </div>
                  </div>
                ))
              ) : (
                <div className="px-4 py-8 text-center text-sm text-slate-500">
                  No predictions have been scored yet. Be the first to play!
                </div>
              )}
            </div>
          )}

          {tab === "chat" && (
            <div className="mx-auto flex h-[65vh] max-w-2xl flex-col overflow-hidden rounded-xl border border-slate-800 bg-slate-900/70">
              <div className="flex items-center justify-between border-b border-slate-800 px-4 py-3">
                <div>
                  <h2 className="font-bold">Fan chat</h2>
                  <p className="text-[11px] text-slate-500">
                    Discuss the match with other fans
                  </p>
                </div>
                <MessageCircle className="text-emerald-400" size={18} />
              </div>

              <div className="flex-1 space-y-3 overflow-y-auto p-4">
                {chatMessages.length ? chatMessages.map((message) => (
                  <div key={message.id} className="max-w-[90%] rounded-xl bg-slate-800 px-3 py-2">
                    <div className="mb-1 text-[11px] font-bold text-emerald-300">
                      {message.name}
                    </div>
                    <p className="break-words text-sm text-slate-200">
                      {message.text}
                    </p>
                  </div>
                )) : (
                  <div className="py-10 text-center text-sm text-slate-500">
                    No messages yet. Start the conversation!
                  </div>
                )}
                <div ref={chatEndRef} />
              </div>

              <form onSubmit={handleChatSubmit} className="border-t border-slate-800 p-3">
                {chatError && (
                  <p className="mb-2 text-xs text-red-300">{chatError}</p>
                )}
                <div className="flex gap-2">
                  <input
                    value={chatText}
                    onChange={(event) => setChatText(event.target.value)}
                    maxLength={500}
                    placeholder={user ? "Write a message..." : "Sign in to chat"}
                    className="min-w-0 flex-1 rounded-lg border border-slate-700 bg-slate-800 px-3 py-3 text-sm outline-none focus:border-emerald-400"
                  />
                  <button
                    disabled={chatBusy || !chatText.trim()}
                    className="rounded-lg bg-emerald-400 px-4 text-slate-950 disabled:opacity-40"
                  >
                    <Send size={17} />
                  </button>
                </div>
                <div className="mt-2 text-[10px] text-slate-500">
                  Messages are moderated. Maximum 5 messages per 10 seconds.
                </div>
              </form>
            </div>
          )}

          {tab === "ask" && (
            <div className="mx-auto max-w-xl rounded-xl border border-slate-800 bg-slate-900/70 p-4 sm:p-6">
              <div className="mb-3 flex items-center gap-2">
                <Sparkles size={20} className="text-emerald-400" />
                <h2 className="text-lg font-bold">Ask the Match</h2>
              </div>
              <p className="mb-4 text-sm leading-6 text-slate-400">
                Ask questions about the current innings score, wickets, overs or run rate. Answers are based on match data.
              </p>

              <form onSubmit={handleAskSubmit} className="space-y-3">
                <textarea
                  value={question}
                  onChange={(event) => setQuestion(event.target.value)}
                  maxLength={300}
                  rows={3}
                  placeholder="Example: What is the current run rate?"
                  className="w-full resize-none rounded-xl border border-slate-700 bg-slate-800 p-3 text-sm outline-none focus:border-emerald-400"
                />
                <button
                  disabled={askBusy || !question.trim()}
                  className="flex w-full items-center justify-center gap-2 rounded-xl bg-emerald-400 py-3 font-bold text-slate-950 disabled:opacity-40"
                >
                  <Sparkles size={16} />
                  {askBusy ? "Thinking..." : "Ask question"}
                </button>
              </form>

              {askError && (
                <p className="mt-3 text-sm text-red-300">{askError}</p>
              )}

              {answer && (
                <div className="mt-4 rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-4">
                  <div className="mb-2 flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-emerald-300">
                    <ShieldCheck size={14} />
                    Match data answer
                  </div>
                  <p className="text-sm leading-6 text-slate-200">{answer}</p>
                </div>
              )}

              <div className="mt-4 text-[11px] leading-5 text-slate-500">
                Match Q&A currently supports score, wickets, overs and run-rate questions. It does not predict winners or future events.
              </div>
            </div>
          )}
        </section>

        <footer className="mt-8 border-t border-slate-800 pt-4 text-center text-[11px] text-slate-600">
          Krikbuzz Live · Real-time cricket, AI commentary and fan predictions
        </footer>
          </div>
        </div>
      </main>

      {/* Authentication modal */}
      {authOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4">
          <div className="w-full max-w-sm rounded-2xl border border-slate-700 bg-[#111c2d] p-5 shadow-2xl">
            <div className="mb-4 flex items-center justify-between">
              <div>
                <h2 className="text-xl font-black">Welcome to Krikbuzz</h2>
                <p className="mt-1 text-xs text-slate-400">
                  Sign in to participate.
                </p>
              </div>
              <button
                onClick={() => setAuthOpen(false)}
                className="rounded-lg px-2 py-1 text-slate-400 hover:bg-slate-800"
              >
                ✕
              </button>
            </div>

            <div className="mb-4 grid grid-cols-2 rounded-lg bg-slate-800 p-1">
              <button
                onClick={() => {
                  setAuthMode("login");
                  setAuthError("");
                }}
                className={`rounded-md py-2 text-sm font-bold ${
                  authMode === "login"
                    ? "bg-emerald-400 text-slate-950"
                    : "text-slate-400"
                }`}
              >
                Login
              </button>
              <button
                onClick={() => {
                  setAuthMode("signup");
                  setAuthError("");
                }}
                className={`rounded-md py-2 text-sm font-bold ${
                  authMode === "signup"
                    ? "bg-emerald-400 text-slate-950"
                    : "text-slate-400"
                }`}
              >
                Sign up
              </button>
            </div>

            <form onSubmit={handleAuthSubmit} className="space-y-3">
              {authMode === "signup" && (
                <input
                  value={authName}
                  onChange={(event) => setAuthName(event.target.value)}
                  required
                  placeholder="Your name"
                  className="w-full rounded-lg border border-slate-700 bg-slate-800 px-3 py-3 text-sm outline-none focus:border-emerald-400"
                />
              )}

              <input
                type="email"
                value={authEmail}
                onChange={(event) => setAuthEmail(event.target.value)}
                required
                placeholder="Email address"
                className="w-full rounded-lg border border-slate-700 bg-slate-800 px-3 py-3 text-sm outline-none focus:border-emerald-400"
              />

              <input
                type="password"
                value={authPassword}
                onChange={(event) => setAuthPassword(event.target.value)}
                required
                minLength={8}
                placeholder="Password (minimum 8 characters)"
                className="w-full rounded-lg border border-slate-700 bg-slate-800 px-3 py-3 text-sm outline-none focus:border-emerald-400"
              />

              {authError && (
                <p className="text-xs leading-5 text-red-300">{authError}</p>
              )}

              <button
                disabled={authBusy}
                className="w-full rounded-lg bg-emerald-400 py-3 font-bold text-slate-950 disabled:opacity-50"
              >
                {authBusy
                  ? "Please wait..."
                  : authMode === "login"
                    ? "Sign in"
                    : "Create account"}
              </button>
            </form>

            <p className="mt-4 text-center text-[10px] text-slate-500">
              Your account is used for predictions and fan chat.
            </p>
          </div>
        </div>
      )}
    </div>
  );
}

export default App;






