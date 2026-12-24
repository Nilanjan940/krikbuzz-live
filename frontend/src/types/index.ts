export interface Match {
  id: string;
  team1: string;
  team2: string;
  status: "SCHEDULED" | "LIVE" | "COMPLETED" | "ABANDONED";
  current_innings: number;
  format?: "T20" | "ODI" | "TEST";
  overs_per_innings?: number;
  series_name?: string | null;
  venue?: string | null;
  scheduled_at?: string | null;
  created_at: string;
  started_at: string | null;
  completed_at?: string | null;
  result?: string | null;
  winner?: string | null;
  simulation_enabled?: boolean;
}

export interface Ball {
  id: number;
  matchId: string;
  innings: number;
  seq: number;
  overNumber: number;
  ballNumber: number;
  batsman: string;
  bowler: string;
  batterRuns: number;
  extras: number;
  totalRuns: number;
  extraType: string | null;
  legalDelivery: boolean;
  wicket: boolean;
  wicketType: string | null;
  commentary: string | null;
  createdAt: string;
}

export interface BallsResponse {
  balls: Ball[];
}

export interface User {
  id: number;
  name: string;
  email: string;
  role: "FAN" | "ADMIN";
}

export interface AuthResponse {
  token: string;
  user: User;
}
