export interface AuthUser {
  id: string
  username: string
  firstName: string
  lastName: string
  email: string
  role: 'ADMIN' | 'CLIENT'
}

export interface LoginRequest {
  username: string
  password: string
}

export interface RegisterRequest extends LoginRequest {
  firstName: string
  lastName: string
  email: string
}

export interface AuthResponse {
  user: AuthUser
  expiresIn: number
}
