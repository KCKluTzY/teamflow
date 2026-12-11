export interface User {
    id: string;
    email: string;
    firstName: string;
    lastName: string;
}

export interface LoginRequest {
    email: string;
    password: string;
}

export interface RegisterRequest {
    email: string;
    password: string;
    firstName: string;
    lastName: string;
}

export interface AccessTokenResponse{
    accessToken: string;
    tokenType: string;
    expiresIn: number; // durée de vie de l'access token, en seconde
}

export interface ApiProblem{
    type?: string;
    title?: string;
    status: number;
    detail?: string;
    code?: string;
    errors?: Record<string, string>;
}

export type AuthStatus ='unknown' | 'authenticated' | 'anonymous';