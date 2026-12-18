export interface PageInfo {
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface PageResponse<T> extends PageInfo {
  content: T[]
}
