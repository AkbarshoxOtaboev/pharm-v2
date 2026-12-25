import api from './axios'
import type {
  ApiResponse,
  CourierMonthStat,
  CourierStatsResponse,
  DailyStatDTO,
  OrderDTO,
  OrderDetailResponse,
  OrderResponse,
  OrderStatResponse,
  OrderStatus,
} from '@/types/api'

export async function fetchDashboardStats() {
  const { data } = await api.get<ApiResponse<OrderStatResponse>>('/statistics/dashboard')
  return data
}

export async function fetchDailyStats() {
  const { data } = await api.get<ApiResponse<DailyStatDTO[]>>('/statistics/daily')
  return data
}

export async function fetchMonthlySales(year?: number) {
  const { data } = await api.get<ApiResponse<number[]>>('/statistics/monthly-sales', {
    params: year ? { year } : undefined,
  })
  return data
}

export async function fetchCourierMonthStats(params: { from?: string; to?: string } = {}) {
  const { data } = await api.get<ApiResponse<CourierMonthStat[]>>('/statistics/couriers/month', {
    params,
  })
  return data
}

export async function fetchCourierStats(
  courierId: number,
  params: { from?: string; to?: string } = {},
) {
  const { data } = await api.get<ApiResponse<CourierStatsResponse>>(
    `/statistics/courier/${courierId}`,
    { params },
  )
  return data
}

export interface OrderListParams {
  id?: number
  phone?: string
  status?: OrderStatus
  statuses?: OrderStatus[]
  userId?: number
  userIds?: number[]
  regionId?: number
  districtId?: number
  regionIds?: number[]
  districtIds?: number[]
  categoryIds?: number[]
  fromDate?: string
  toDate?: string
  page?: number
  size?: number
}

export interface OrderDeliveredInfoResponse {
  image?: string
  comment?: string
  createdAt?: string
}

export async function fetchOrders(params: OrderListParams = {}) {
  const { data } = await api.get<ApiResponse<OrderResponse[]>>('/orders', {
    params,
    paramsSerializer: { indexes: null },
  })
  return data
}

export interface OrderExcelParams {
  userIds?: number[]
  regionIds?: number[]
  districtIds?: number[]
  categoryIds?: number[]
  status?: OrderStatus
  statuses?: OrderStatus[]
  fromDate: string
  toDate: string
}

/** Filtrlangan buyurtmalar Excel (.xlsx) yuklab olish. */
export async function downloadOrdersExcel(params: OrderExcelParams) {
  const res = await api.get<Blob>('/orders/export', {
    params,
    paramsSerializer: { indexes: null },
    responseType: 'blob',
  })
  const contentType = String(res.headers['content-type'] || '')
  if (contentType.includes('application/json')) {
    const text = await res.data.text()
    let message = 'Export failed'
    try {
      const json = JSON.parse(text) as { error?: { message?: string }; message?: string }
      message = json.error?.message || json.message || message
    } catch {
      /* ignore */
    }
    throw new Error(message)
  }
  const disposition = res.headers['content-disposition'] as string | undefined
  let filename = `orders_${params.fromDate}_${params.toDate}.xlsx`
  const star = disposition?.match(/filename\*=UTF-8''([^;]+)/i)
  const plain = disposition?.match(/filename="?([^";]+)"?/i)
  if (star?.[1]) filename = decodeURIComponent(star[1].trim())
  else if (plain?.[1]) filename = plain[1].trim()

  const url = URL.createObjectURL(res.data)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

export async function fetchOrder(id: number) {
  const { data } = await api.get<ApiResponse<OrderDetailResponse>>(`/orders/${id}`)
  return data
}

export async function fetchOrderComments(orderId: number) {
  const { data } = await api.get<ApiResponse<OrderDeliveredInfoResponse[]>>(
    `/orders/${orderId}/comments`,
  )
  return data
}

export async function createOrder(dto: OrderDTO) {
  const { data } = await api.post<ApiResponse<null>>('/orders', dto)
  return data
}

export async function updateOrder(id: number, dto: OrderDTO) {
  const { data } = await api.put<ApiResponse<null>>(`/orders/${id}`, dto)
  return data
}

export async function updateOrderStatus(id: number, status: string, comment?: string) {
  const trimmed = comment?.trim()
  const { data } = await api.patch<ApiResponse<null>>(`/orders/${id}/status`, {
    status,
    ...(trimmed ? { comment: trimmed } : {}),
  })
  return data
}
