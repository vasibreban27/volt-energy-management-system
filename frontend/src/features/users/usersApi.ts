import { get, post, put, remove } from '../../api/httpClient'
import { authenticatedRequest } from '../../api/authenticatedRequest'
import { resourcePath } from '../../api/resourcePath'
import type {
  AccountDeletion,
  CreateAccountRequest,
  ProfileFields,
  UserFields,
  UserPage,
  UserProfile,
  UserSort,
} from './types'

export const usersApi = {
  me: (signal?: AbortSignal) =>
    authenticatedRequest(() => get<UserProfile>('/api/users/me', { signal })),
  updateMe: (fields: ProfileFields) =>
    authenticatedRequest(() => put<UserProfile>('/api/users/me', fields)),
  list: (
    page: number,
    size: number,
    sort: UserSort = 'username,asc',
    signal?: AbortSignal,
    search = '',
  ) =>
    authenticatedRequest(() => {
      const query = new URLSearchParams({
        page: String(page),
        size: String(size),
        sort,
      })
      if (!sort.startsWith('username,')) query.append('sort', 'username,asc')
      if (search.trim()) query.set('search', search.trim())
      return get<UserPage>(`/api/users?${query}`, { signal })
    }),
  get: (id: string, signal?: AbortSignal) =>
    authenticatedRequest(() =>
      get<UserProfile>(resourcePath('users', id), { signal }),
    ),
  create: (fields: CreateAccountRequest) =>
    authenticatedRequest(() =>
      post<UserProfile>('/api/auth/admin/users', fields),
    ),
  update: (id: string, fields: UserFields) =>
    authenticatedRequest(() =>
      put<UserProfile>(resourcePath('users', id), fields),
    ),
  pendingDeletions: (signal?: AbortSignal) =>
    authenticatedRequest(() =>
      get<AccountDeletion[]>('/api/auth/admin/user-deletions', { signal }),
    ),
  remove: (id: string) =>
    authenticatedRequest(() =>
      remove<AccountDeletion>(`/api/auth/admin/users/${encodeURIComponent(id)}`),
    ),
}
