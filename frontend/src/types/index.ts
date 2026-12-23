export interface Match {
  id: string;
  team1: string;
  team2: string;
  status: "SCHEDULED" | "LIVE" | "COMPLETED";
  current_innings: number;
  created_at: string;
  started_at: string | null;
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
