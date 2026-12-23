import api from './axios'
import type { ApiResponse, InventorySessionResponse } from '@/types/api'

export async function fetchInventorySessions() {
  const { data } = await api.get<ApiResponse<InventorySessionResponse[]>>('/inventory')
  return data
}

export async function fetchInventorySession(id: number) {
  const { data } = await api.get<ApiResponse<InventorySessionResponse>>(`/inventory/${id}`)
  return data
}

export async function createInventorySession(payload: {
  scope: string
  courierId?: number
  comment?: string
}) {
  const { data } = await api.post<ApiResponse<InventorySessionResponse>>('/inventory', payload)
  return data
}

export async function saveInventoryCounts(
  id: number,
  items: { lineId: number; quantity: number; reason?: string }[],
) {
  const { data } = await api.put<ApiResponse<InventorySessionResponse>>(`/inventory/${id}/counts`, { items })
  return data
}

export async function submitInventorySession(id: number) {
  const { data } = await api.post<ApiResponse<InventorySessionResponse>>(`/inventory/${id}/submit`)
  return data
}

export async function saveInventoryRecount(
  id: number,
  items: { lineId: number; quantity: number; reason?: string }[],
) {
  const { data } = await api.put<ApiResponse<InventorySessionResponse>>(`/inventory/${id}/recount`, { items })
  return data
}

export async function approveInventorySession(id: number) {
  const { data } = await api.post<ApiResponse<InventorySessionResponse>>(`/inventory/${id}/approve`)
  return data
}

export async function cancelInventorySession(id: number) {
  const { data } = await api.post<ApiResponse<InventorySessionResponse>>(`/inventory/${id}/cancel`)
  return data
}
