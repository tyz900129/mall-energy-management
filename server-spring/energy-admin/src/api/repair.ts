import http from './http'

// 响应拦截器已自动解包 data.data，但 TS 仍声明为 AxiosResponse，统一断言为 any
const httpGet = (url: string, params?: any) => http.get(url, { params }) as any
const httpPost = (url: string, data?: any) => http.post(url, data) as any

export const repairApi = {
  // 公开：排队看板 / 进度查询 / 提交
  board: () => http.get('/api/v1/repair/public/board') as any,
  videoFeedback: (data: any) => http.post('/api/v1/repair/public/video-feedback', data) as any,
  uploadVideo: (form: FormData, onProgress?: (percent: number) => void) =>
    http.post('/api/v1/repair/config/video-upload', form, {
      timeout: 30 * 60 * 1000,
      onUploadProgress: (e: any) => {
        if (e.total) onProgress?.(Math.min(99, Math.round((e.loaded * 100) / e.total)))
      },
    }) as any,
  track: (params: any) => httpGet('/api/v1/repair/public/track', params),
  preCheck: (data: { title: string; description: string }) =>
    http.post('/api/v1/repair/public/pre-check', data) as any,
  submit: (data: any) => http.post('/api/v1/repair/tickets/submit', data) as any,

  // 工作台看板
  dashboard: () => http.get('/api/v1/repair/dashboard') as any,

  // 工单列表 / 详情
  tickets: (params: any) => httpGet('/api/v1/repair/tickets', params),
  detail: (id: number) => http.get(`/api/v1/repair/tickets/${id}`) as any,
  myTickets: () => http.get('/api/v1/repair/tickets/mine') as any,
  myTasks: () => http.get('/api/v1/repair/tickets/my-tasks') as any,
  engineering: () => http.get('/api/v1/repair/tickets/engineering') as any,
  engineeringClose: (id: number, data: any) => http.post(`/api/v1/repair/tickets/${id}/engineering-close`, data) as any,

  // 状态机
  claim: (id: number) => http.post(`/api/v1/repair/tickets/${id}/claim`) as any,
  assign: (id: number, data: any) => http.post(`/api/v1/repair/tickets/${id}/assign`, data) as any,
  accept: (id: number) => http.post(`/api/v1/repair/tickets/${id}/accept`) as any,
  start: (id: number) => http.post(`/api/v1/repair/tickets/${id}/start`) as any,
  arrive: (id: number) => http.post(`/api/v1/repair/tickets/${id}/arrive`) as any,
  reject: (id: number, data: any) => http.post(`/api/v1/repair/tickets/${id}/reject`, data) as any,
  close: (id: number, data: any) => http.post(`/api/v1/repair/tickets/${id}/close`, data) as any,

  // 配置管理
  configVideoRules: () => http.get('/api/v1/repair/config/video-rules') as any,
  configVideos: () => http.get('/api/v1/repair/config/video-list') as any,
  createVideoRule: (data: any) => http.post('/api/v1/repair/config/video-rules', data) as any,
  updateVideoRule: (id: number, data: any) => http.put(`/api/v1/repair/config/video-rules/${id}`, data) as any,
  deleteVideoRule: (id: number) => http.delete(`/api/v1/repair/config/video-rules/${id}`) as any,
  configKeywords: () => http.get('/api/v1/repair/config/keywords') as any,
  createKeyword: (data: any) => http.post('/api/v1/repair/config/keywords', data) as any,
  updateKeyword: (id: number, data: any) => http.put(`/api/v1/repair/config/keywords/${id}`, data) as any,
  deleteKeyword: (id: number) => http.delete(`/api/v1/repair/config/keywords/${id}`) as any,
  configLocations: () => http.get('/api/v1/repair/config/locations') as any,
  createLocation: (data: any) => http.post('/api/v1/repair/config/locations', data) as any,
  updateLocation: (id: number, data: any) => http.put(`/api/v1/repair/config/locations/${id}`, data) as any,
  deleteLocation: (id: number) => http.delete(`/api/v1/repair/config/locations/${id}`) as any,
  entryOptions: () => http.get('/api/v1/repair/public/entry-options') as any,
  floorQr: (floor: string) => http.get('/api/v1/repair/config/floor-qr', { params: { floor }, responseType: 'blob' }) as any,

  // 统计
  statsSummary: (params: any) => httpGet('/api/v1/repair/stats/summary', params),
  statsByDept: (params: any) => httpGet('/api/v1/repair/stats/by-dept', params),
  statsByFloor: (params: any) => httpGet('/api/v1/repair/stats/by-floor', params),
  statsKeywordCloud: (params: any) => httpGet('/api/v1/repair/stats/keyword-cloud', params),
  statsVideoSelfHelp: (params: any) => httpGet('/api/v1/repair/stats/video-self-help', params),
}
