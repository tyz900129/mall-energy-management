import http from './http'

// 响应拦截器已自动解包 data.data，但 TS 仍声明为 AxiosResponse，统一断言为 any
const httpGet = (url: string, params?: any) => http.get(url, { params }) as any
const httpPost = (url: string, data?: any) => http.post(url, data) as any

export const repairApi = {
  // 公开提交
  preCheck: (data: { title: string; description: string }) =>
    http.post('/api/v1/repair/public/pre-check', data) as any,
  submit: (data: any) => http.post('/api/v1/repair/public/submit', data) as any,

  // 工作台看板
  dashboard: () => http.get('/api/v1/repair/dashboard') as any,

  // 工单列表
  tickets: (params: any) => httpGet('/api/v1/repair/tickets', params),

  // 状态机
  claim: (id: number) => http.post(`/api/v1/repair/tickets/${id}/claim`) as any,
  assign: (id: number, data: any) => http.post(`/api/v1/repair/tickets/${id}/assign`, data) as any,
  accept: (id: number) => http.post(`/api/v1/repair/tickets/${id}/accept`) as any,
  start: (id: number) => http.post(`/api/v1/repair/tickets/${id}/start`) as any,
  close: (id: number, data: any) => http.post(`/api/v1/repair/tickets/${id}/close`, data) as any,

  // 统计
  statsSummary: (params: any) => httpGet('/api/v1/repair/stats/summary', params),
  statsByDept: (params: any) => httpGet('/api/v1/repair/stats/by-dept', params),
  statsByFloor: (params: any) => httpGet('/api/v1/repair/stats/by-floor', params),
  statsKeywordCloud: (params: any) => httpGet('/api/v1/repair/stats/keyword-cloud', params),
}
