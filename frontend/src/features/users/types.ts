import type { AuthUser } from '../auth/types'
import type { PageResponse } from '../../api/types'

export interface UserProfile extends AuthUser {
  createdAt: string
  updatedAt: string
}

export type UserFields = Pick<
  AuthUser,
  'username' | 'firstName' | 'lastName' | 'email' | 'role'
>
export type ProfileFields = Omit<UserFields, 'role'>

export interface CreateAccountRequest extends UserFields {
  password: string
}
export type UserPage = PageResponse<UserProfile>
export type UserSort =
  | 'username,asc'
  | 'username,desc'
  | 'firstName,asc'
  | 'lastName,asc'
  | 'email,asc'
  | 'role,asc'

export interface AccountDeletion {
  userId: string
  step: 'DEVICES' | 'PROFILE' | 'CREDENTIALS' | 'COMPLETED'
  attempts: number
  nextAttemptAt: string | null
  lastError: string | null
  createdAt: string
  completedAt: string | null
}
