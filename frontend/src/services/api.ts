
import type { Match, Ball, BallsResponse, AuthResponse } from "../types";

const API_ORIGIN = (import.meta.env.VITE_API_BASE_URL || "").replace(/\/$/, "");
const API_BASE = `${API_ORIGIN}/api`;

export async function apiRequest<T>(
  endpoint: string,
  options: RequestInit = {},
  token?: string
): Promise<T> {
  const headers = new Headers(options.headers);

  if (options.body && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  const response = await fetch(`${API_BASE}${endpoint}`, {
    ...options,
    headers,
  });

  if (!response.ok) {
    const message = await response.text();
    throw new Error(message || `Request failed: ${response.status}`);
  }

  return response.json() as Promise<T>;
}

export interface BattingStats {
  batter: string;
  runs: number;
  balls: number;
  fours: number;
  sixes: number;
  strikeRate: number;
}

export interface BowlingStats {
  bowler: string;
  overs: string;
  legalBalls: number;
  runs: number;
  wickets: number;
  economy: number;
}

export interface OverHistory {
  over: number;
  runs: number;
  wickets: number;
  legalBalls: number;
  overs: string;
}

export interface InningsScorecard {
  innings: number;
  runs: number;
  wickets: number;
  overs: string;
  legalBalls: number;
  runRate: number;
  extras: number;
  batting: BattingStats[];
  bowling: BowlingStats[];
  overHistory: OverHistory[];
}

export interface ScorecardResponse {
  matchId: string;
  innings: InningsScorecard[];
}

export interface PredictionContext {
  available: boolean;
  innings?: number;
  over?: number;
}

export interface PredictionResult {
  id: number;
  innings: number;
  over: number;
  predictedBucket: "0-5" | "6-10" | "11+";
  overStatus: "OPEN" | "LOCKED" | "COMPLETED";
  actualBucket: "0-5" | "6-10" | "11+" | null;
  actualRuns: number;
  points: number;
  createdAt: string;
}

export interface LeaderboardEntry {
  rank: number;
  userId: number;
  name: string;
  points: number;
  predictions: number;
}

export interface ChatMessage {
  id: number;
  matchId: string;
  userId: number;
  name: string;
  text: string;
  createdAt: string;
}

export interface ChatHistoryResponse {
  messages: ChatMessage[];
}

export interface AskResponse {
  answer: string;
}

// Matches and deliveries

export function getMatches(): Promise<Match[]> {
  return apiRequest<Match[]>("/matches");
}

export async function getBalls(
  matchId: string,
  since = 0
): Promise<Ball[]> {
  const result = await apiRequest<BallsResponse | Ball[]>(
    `/matches/${encodeURIComponent(matchId)}/balls?since=${since}`
  );

  return Array.isArray(result) ? result : result.balls;
}

export function getScorecard(
  matchId: string
): Promise<ScorecardResponse> {
  return apiRequest<ScorecardResponse>(
    `/matches/${encodeURIComponent(matchId)}/scorecard`
  );
}

// Authentication

export function login(
  email: string,
  password: string
): Promise<AuthResponse> {
  return apiRequest<AuthResponse>("/auth/login", {
    method: "POST",
    body: JSON.stringify({ email, password }),
  });
}

export function signup(
  name: string,
  email: string,
  password: string
): Promise<AuthResponse> {
  return apiRequest<AuthResponse>("/auth/signup", {
    method: "POST",
    body: JSON.stringify({ name, email, password }),
  });
}

export function getCurrentUser(token: string) {
  return apiRequest<{ user: AuthResponse["user"] }>(
    "/auth/me",
    {},
    token
  );
}

// Predictions

export function getPredictionContext(
  matchId: string
): Promise<PredictionContext> {
  return apiRequest<PredictionContext>(
    `/matches/${encodeURIComponent(matchId)}/prediction-context`
  );
}

export async function getMyPredictions(
  matchId: string,
  token: string
): Promise<PredictionResult[]> {
  const result = await apiRequest<{ predictions: PredictionResult[] }>(
    `/matches/${encodeURIComponent(matchId)}/predictions/mine`,
    {},
    token
  );

  return result.predictions;
}

export function submitPrediction(
  matchId: string,
  innings: number,
  over: number,
  bucket: "0-5" | "6-10" | "11+",
  token: string
) {
  return apiRequest(
    `/matches/${encodeURIComponent(matchId)}/predictions`,
    {
      method: "POST",
      body: JSON.stringify({ innings, over, bucket }),
    },
    token
  );
}

export async function getLeaderboard(
  matchId: string
): Promise<LeaderboardEntry[]> {
  const result = await apiRequest<{
    leaderboard: LeaderboardEntry[];
  }>(
    `/matches/${encodeURIComponent(matchId)}/leaderboard`
  );

  return result.leaderboard;
}

// Fan chat

export async function getChatMessages(
  matchId: string
): Promise<ChatMessage[]> {
  const result = await apiRequest<ChatHistoryResponse>(
    `/matches/${encodeURIComponent(matchId)}/chat`
  );

  return result.messages;
}

export function sendChatMessage(
  matchId: string,
  text: string,
  token: string
) {
  return apiRequest<ChatMessage>(
    `/matches/${encodeURIComponent(matchId)}/chat`,
    {
      method: "POST",
      body: JSON.stringify({ text }),
    },
    token
  );
}

// Ask the Match

export async function askMatch(
  matchId: string,
  question: string,
  token: string
): Promise<AskResponse> {
  return apiRequest<AskResponse>(
    `/matches/${encodeURIComponent(matchId)}/ask`,
    {
      method: "POST",
      body: JSON.stringify({ question }),
    },
    token
  );
}

export interface MatchHistoryFilters {
  format?: string;
  team?: string;
  status?: string;
  series?: string;
  from?: string;
  to?: string;
}

export function getMatchHistory(
  filters: MatchHistoryFilters = {}
): Promise<Match[]> {
  const params = new URLSearchParams();

  Object.entries(filters).forEach(([key, value]) => {
    if (value?.trim()) params.set(key, value.trim());
  });

  const query = params.toString();
  return apiRequest<Match[]>(`/matches/history${query ? `?${query}` : ""}`);
}

