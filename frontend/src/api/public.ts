import { httpGet } from './http'
import type { PageResult } from '@/types/api'
import type { ApplicableSpecies, ServiceItemType } from '@/types/enums'
import type {
  HomeData,
  PublicGroomer,
  PublicReview,
  PublicServiceDetailData,
  PublicServicesData
} from '@/types/models'

export interface PublicServicesQuery {
  categoryId?: number
  itemType?: ServiceItemType | string
  species?: ApplicableSpecies | string
  keyword?: string
}

export interface PublicReviewsQuery {
  groomerId?: number
  minRating?: number
  hasImages?: boolean
  page?: number
  size?: number
}

export function getHomeApi(): Promise<HomeData> {
  return httpGet<HomeData>('/public/home')
}

export function listPublicServicesApi(params?: PublicServicesQuery): Promise<PublicServicesData> {
  return httpGet<PublicServicesData>('/public/services', { params })
}

export function getPublicServiceDetailApi(id: number): Promise<PublicServiceDetailData> {
  return httpGet<PublicServiceDetailData>(`/public/services/${id}`)
}

export function listPublicGroomersApi(species?: ApplicableSpecies | string): Promise<PublicGroomer[]> {
  return httpGet<PublicGroomer[]>('/public/groomers', {
    params: species ? { species } : undefined
  })
}

export function listPublicReviewsApi(
  params?: PublicReviewsQuery
): Promise<PageResult<PublicReview>> {
  return httpGet<PageResult<PublicReview>>('/public/reviews', { params })
}
