import api from './axios'
import type { ApiResponse, AuditLogResponse } from '@/types/api'

export interface AuditLogListParams {
  username?: string
  httpMethod?: string
  endpoint?: string
  ipAddress?: string
  action?: string
  success?: boolean
  fromDate?: string
  toDate?: string
  page?: number
  size?: number
}

export async function fetchAuditLogs(params: AuditLogListParams = {}) {
  const { data } = await api.get<ApiResponse<AuditLogResponse[]>>('/audit-logs', { params })
  return data
}

export async function fetchAuditLog(id: number) {
  const { data } = await api.get<ApiResponse<AuditLogResponse>>(`/audit-logs/${id}`)
  return data
}

export async function fetchAuditRetention() {
  const { data } = await api.get<ApiResponse<{ retentionDays: number }>>('/audit-logs/retention')
  return data
}

export async function downloadAuditLogsExcel(params: AuditLogListParams = {}) {
  const res = await api.get<Blob>('/audit-logs/export', {
    params,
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
  let filename = 'audit-logs.xlsx'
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
