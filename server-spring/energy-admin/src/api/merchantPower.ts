import http from './http'

/**
 * axios 拦截器已统一解包 ApiResponse；这里补回业务返回类型，
 * 避免页面拿到 AxiosResponse 类型。
 */
function get<T>(url: string, config?: Record<string, unknown>): Promise<T> {
  return http.get(url, config) as unknown as Promise<T>
}

function post<T>(url: string, data?: unknown, config?: Record<string, unknown>): Promise<T> {
  return http.post(url, data, config) as unknown as Promise<T>
}

function put<T>(url: string, data?: unknown): Promise<T> {
  return http.put(url, data) as unknown as Promise<T>
}

function patch<T>(url: string, data?: unknown): Promise<T> {
  return http.patch(url, data) as unknown as Promise<T>
}

export interface PowerDevice {
  id: number
  merchantId: number
  merchantCode?: string
  merchantName?: string
  contactName?: string
  contactPhone?: string
  stallId: number
  stallCode?: string
  stallName?: string
  floorName?: string
  managerUserId?: number
  managerName?: string
  managerPhone?: string
  deviceName: string
  deviceType?: string
  deviceTypeLabel?: string
  brand?: string
  model?: string
  ratedPowerKw?: number
  quantity?: number
  totalPowerKw?: number
  checkCycle?: string
  checkCycleLabel?: string
  cycleDays?: number
  lastCheckAt?: string
  nextCheckAt?: string
  status?: string
  archivedAt?: string
  archiveReason?: string
  remark?: string
  createdBy?: string
  updatedBy?: string
  createdAt?: string
  updatedAt?: string
}

export interface PowerDevicePayload {
  merchantId: number
  stallId: number
  deviceName: string
  deviceType?: string
  brand?: string
  model?: string
  ratedPowerKw?: number | null
  quantity?: number
  checkCycle?: string
  cycleDays?: number | null
  lastCheckAt?: string
  nextCheckAt?: string
  remark?: string
}

export interface PowerDeviceQuery {
  keyword?: string
  merchantId?: number
  stallId?: number
  deviceType?: string
  status?: string
  dueSoon?: boolean
  pageNum?: number
  pageSize?: number
}

export interface MerchantOption {
  id: number
  merchantCode: string
  merchantName: string
  contactName?: string
  contactPhone?: string
  stallCount?: number
}

export interface StallOption {
  id: number
  stallCode: string
  stallName: string
  floorName?: string
  merchantBound?: boolean
}

export interface ImportResult {
  successCount: number
  failureCount: number
  errors: string[]
}

export interface PowerCheckDevice {
  id: number
  deviceName: string
  deviceType?: string
  deviceTypeLabel?: string
  brand?: string
  model?: string
  ratedPowerKw?: number
  quantity?: number
  checkCycle?: string
  cycleLabel?: string
  cycleDays?: number
  lastCheckAt?: string | null
  nextCheckAt?: string | null
}

export interface PowerCheckForm {
  stallId: number
  stallCode: string
  stallName?: string
  floorCode?: string
  floorName?: string
  areaName?: string
  merchantId: number
  merchantCode: string
  merchantName: string
  contactName?: string
  contactPhone?: string
  managerName?: string
  managerPhone?: string
  checkerId?: number
  checkerName?: string
  checkTime?: string
  deviceCount: number
  devices: PowerCheckDevice[]
}

export type PowerCheckResultValue = 'IN_USE' | 'IDLE' | 'ABNORMAL'

export interface PowerCheckItemPayload {
  deviceId: number
  result: PowerCheckResultValue
  note?: string
  photoUrls?: string[]
}

export interface PowerCheckPayload {
  planId?: number
  remark?: string
  items: PowerCheckItemPayload[]
}

export interface PowerCheckResult {
  checkId: number
  checkNo: string
  result: 'PASS' | 'ISSUE'
  issueCount: number
  issueId?: number | null
  checkedAt: string
}

export interface DueStall {
  stallId: number
  stallCode: string
  stallName?: string
  floorCode?: string
  floorName?: string
  token?: string
  merchantId: number
  merchantCode: string
  merchantName: string
  deviceCount: number
  dueCount: number
  lastCheckAt?: string | null
  planId?: number | null
}

export interface UploadedPhoto {
  id: string
  fileName?: string
  fileSize?: number
  url: string
  thumbUrl: string
}

export const merchantPowerApi = {
  page: (params: PowerDeviceQuery) =>
    get<{ records: PowerDevice[]; total: number; size: number; current: number }>(
      '/api/v1/merchant-power/devices',
      { params }
    ),
  get: (id: number) => get<PowerDevice>(`/api/v1/merchant-power/devices/${id}`),
  create: (data: PowerDevicePayload) => post<number>('/api/v1/merchant-power/devices', data),
  update: (id: number, data: PowerDevicePayload) =>
    put<void>(`/api/v1/merchant-power/devices/${id}`, data),
  archive: (id: number, reason: string) =>
    post<void>(`/api/v1/merchant-power/devices/${id}/archive`, { reason }),
  exportExcel: (params: PowerDeviceQuery) =>
    get<Blob>('/api/v1/merchant-power/devices/export', { params, responseType: 'blob' }),
  template: () => get<Blob>('/api/v1/merchant-power/devices/import-template', { responseType: 'blob' }),
  importExcel: (file: File) => {
    const data = new FormData()
    data.append('file', file)
    return post<ImportResult>('/api/v1/merchant-power/devices/import', data, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  merchants: (keyword?: string) =>
    get<MerchantOption[]>('/api/v1/merchant-power/merchants', { params: { keyword } }),
  stalls: (merchantId: number) =>
    get<StallOption[]>('/api/v1/merchant-power/stalls', { params: { merchantId } }),
  updateContact: (merchantId: number, data: { contactName?: string; contactPhone?: string }) =>
    patch<void>(`/api/v1/merchant-power/merchants/${merchantId}/contact`, data),
  checkForm: (token: string) =>
    get<PowerCheckForm>(`/api/v1/merchant-power/stalls/${encodeURIComponent(token)}/check-form`),
  submitCheck: (token: string, data: PowerCheckPayload) =>
    post<PowerCheckResult>(`/api/v1/merchant-power/stalls/${encodeURIComponent(token)}/checks`, data),
  dueStalls: (planId?: number) =>
    get<DueStall[]>('/api/v1/merchant-power/checks/due-stalls', { params: { planId } }),
  uploadCheckPhoto: (token: string, file: File) => {
    const data = new FormData()
    data.append('file', file)
    return post<UploadedPhoto>(`/api/v1/merchant-power/stalls/${encodeURIComponent(token)}/photos`, data, {
      params: { fieldCode: 'powerCheck' },
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  }
}
