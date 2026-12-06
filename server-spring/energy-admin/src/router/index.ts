import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { firstAccessiblePath } from './menu'

const routes = [
  { path: '/login', name: 'Login', component: () => import('@/views/Login.vue'), meta: { public: true } },
  { path: '/verify/:token', name: 'MobileVerification', component: () => import('@/views/MobileVerification.vue'), meta: { public: true, title: '现场设备核验' } },
  { path: '/construction-public/:token', name: 'ConstructionPublic', component: () => import('@/views/ConstructionPublic.vue'), meta: { public: true, title: '施工许可证与现场巡检' } },
  { path: '/access/visitor-apply', name: 'VisitorApply', component: () => import('@/views/VisitorApply.vue'), meta: { public: true, title: '访客门禁申请' } },
  { path: '/operation/stall/:token', name: 'OperationStallScan', component: () => import('@/views/OperationStallScan.vue'), meta: { public: true, title: '铺位服务' } },
  { path: '/warehouse/inspect', name: 'WarehouseInspectForm', component: () => import('@/views/WarehouseInspectForm.vue'), meta: { public: true, title: '仓库巡检' } },
  { path: '/warehouse/rectify/:token', name: 'QrRectify', component: () => import('@/views/QrRectify.vue'), meta: { public: true, title: '整改提交' } },
  { path: '/merchant-power/check', name: 'MerchantPowerCheck', component: () => import('@/views/MerchantPowerCheck.vue'), meta: { public: true, title: '商户用电安全检查' } },
  { path: '/repair/submit', name: 'RepairSubmit', component: () => import('@/views/repair/RepairSubmit.vue'), meta: { title: '我要报修', permission: 'repair.create' } },
  { path: '/repair/entry', name: 'RepairEntry', component: () => import('@/views/repair/RepairSubmit.vue'), meta: { title: '我要报修', permission: 'repair.create' } },
  { path: '/repair/status', name: 'RepairStatus', component: () => import('@/views/repair/RepairStatus.vue'), meta: { title: '我的报修', permission: 'repair.create' } },
  { path: '/operation/accountability/:id/print', name: 'OperationAccountabilityPrint', component: () => import('@/views/OperationAccountabilityPrint.vue'), meta: { title: '打印追责单', permission:'operation.accountability.view' } },
  { path: '/patrol/entry', name: 'PatrolEntry', component: () => import('@/views/PatrolEntry.vue'), meta: { public: true, title: '今日巡场', identityPermission: 'patrol.submit' } },
  { path: '/patrol/form', name: 'PatrolForm', component: () => import('@/views/PatrolForm.vue'), meta: { public: true, title: '点位巡检', identityPermission: 'patrol.submit' } },
  { path: '/patrol/i/:token', name: 'PatrolIssueFeedback', component: () => import('@/views/PatrolIssueFeedback.vue'), meta: { public: true, title: '问题整改反馈' } },
  { path: '/calendar/receipt/:token', name: 'CalendarReceipt', component: () => import('@/views/CalendarReceipt.vue'), meta: { public: true, title: '任务回执' } },
  { path: '/patrol/d/:token', name: 'PatrolDeptWorkbench', component: () => import('@/views/PatrolDeptWorkbench.vue'), meta: { public: true, title: '部门整改工作台' } },
  { path: '/ops-patrol/entry', name: 'OpsPatrolEntry', component: () => import('@/views/OpsPatrolEntry.vue'), meta: { public: true, title: '营运巡场填报', identityPermission: 'ops.patrol.execute' } },
  { path: '/complaints/quick', name: 'ComplaintQuickForm', component: () => import('@/views/ComplaintQuickForm.vue'), meta: { title: '客诉快速登记', permission: 'complaint.create' } },
  {
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'Dashboard', component: () => import('@/views/Dashboard.vue'), meta: { title: '工作台', permission:'dashboard.view' } },
      { path: 'no-permission', name: 'NoPermission', component: () => import('@/views/NoPermission.vue'), meta: { title: '无访问权限' } },
      { path: 'workflow', name: 'WorkflowList', component: () => import('@/views/WorkflowList.vue'), meta: { title: '流程中心', permission:'workflow.view' } },
      { path: 'workflow/new-merchant', name: 'WorkflowNewMerchant', component: () => import('@/views/WorkflowNewMerchant.vue'), meta: { title: '水电费变更', permission:'workflow.create' } },
      { path: 'workflow/merchant-query', name: 'MerchantQuery', component: () => import('@/views/MerchantQuery.vue'), meta: { title: '商户账户查询', permission:'merchant.query' } },
      { path: 'workflow/:id', name: 'WorkflowDetail', component: () => import('@/views/WorkflowDetail.vue'), meta: { title: '流程详情', permission:'workflow.view' } },
      { path: 'construction', name: 'ConstructionWorkflowList', component: () => import('@/views/ConstructionWorkflowList.vue'), meta: { title: '商户施工流程', permission:'construction.view' } },
      { path: 'construction/new', name: 'ConstructionWorkflowForm', component: () => import('@/views/ConstructionWorkflowForm.vue'), meta: { title: '商户施工申请', permission:'construction.create' } },
      { path: 'construction/inspection-config', name: 'ConstructionInspectionConfig', component: () => import('@/views/ConstructionInspectionConfig.vue'), meta: { title: '施工巡检配置', permission:'construction.inspection.config.view' } },
      { path: 'construction/:id', name: 'ConstructionWorkflowDetail', component: () => import('@/views/ConstructionWorkflowDetail.vue'), meta: { title: '施工流程详情', permission:'construction.view' } },
      { path: 'construction/:id/permit', name: 'ConstructionPermit', component: () => import('@/views/ConstructionPermit.vue'), meta: { title: '商户施工许可证', permission:'construction.view' } },
      { path: 'platform/config', name: 'PlatformConfig', component: () => import('@/views/PlatformConfig.vue'), meta: { title: '源平台配置', permission:'integration.config.view' } },
      { path: 'platform/sync', name: 'PlatformSync', component: () => import('@/views/PlatformSync.vue'), meta: { title: '数据同步', permission:'integration.sync.view' } },
      { path: 'platform/sync/log', name: 'PlatformSyncLog', component: () => import('@/views/PlatformSyncLog.vue'), meta: { title: '同步日志详情', permission:'integration.sync.view' } },
      { path: 'energy/devices', name: 'DeviceGroup', component: () => import('@/views/DeviceGroup.vue'), meta: { title: '设备分析维度', permission:'energy.dimension.view' } },
      { path: 'energy/sync', name: 'UsageSync', component: () => import('@/views/UsageSync.vue'), meta: { title: '历史用量同步', permission:'energy.sync.view' } },
      { path: 'energy/bills', name: 'UtilityBill', component: () => import('@/views/UtilityBill.vue'), meta: { title: '水电账单录入', permission:'energy.bill.view' } },
      { path: 'energy/arrears', name: 'ArrearsNotification', component: () => import('@/views/ArrearsNotification.vue'), meta: { title: '欠费通知', permission:'energy.arrears.view' } },
      { path: 'energy/account-anomalies', name: 'AccountAnomalyMonitor', component: () => import('@/views/AccountAnomalyMonitor.vue'), meta: { title: '账户异动监控', permission:'energy.anomaly.view' } },
      { path: 'energy/balance-warnings', name: 'BalanceWarning', component: () => import('@/views/BalanceWarning.vue'), meta: { title: '余额预警通知', permission:'energy.balance-warning.view' } },
      { path: 'energy/device-alerts', name: 'DeviceOfflineAlert', component: () => import('@/views/DeviceOfflineAlert.vue'), meta: { title: '设备离线告警', permission:'energy.offline.view' } },
      { path: 'energy/exception-accounts', name: 'ExceptionAccountNotify', component: () => import('@/views/ExceptionAccountNotify.vue'), meta: { title: '账户异常通知', permission:'energy.exception.view' } },
      { path: 'energy/dashboard', name: 'UsageDashboard', component: () => import('@/views/UsageDashboard.vue'), meta: { title: '用量数据大屏', permission:'energy.dashboard.view' } },
      { path: 'energy/analysis', name: 'UsageAnalysis', component: () => import('@/views/UsageAnalysis.vue'), meta: { title: '用量分析', permission:'energy.analysis.view' } },
      { path: 'power/topology', name: 'PowerTopology', component: () => import('@/views/PowerTopology.vue'), meta: { title: '配电拓扑管理', permission:'facility.power.view' } },
      { path: 'facility/water-supply', name: 'WaterSupplyTopology', component: () => import('@/views/FacilityTopology.vue'), props: { systemType: 'WATER_SUPPLY' }, meta: { title: '供水拓扑管理', permission:'facility.water.view' } },
      { path: 'facility/drainage', name: 'DrainageTopology', component: () => import('@/views/FacilityTopology.vue'), props: { systemType: 'DRAINAGE' }, meta: { title: '排水拓扑管理', permission:'facility.drainage.view' } },
      { path: 'facility/oil-exhaust', name: 'OilExhaustTopology', component: () => import('@/views/FacilityTopology.vue'), props: { systemType: 'OIL_EXHAUST' }, meta: { title: '排油烟拓扑管理', permission:'facility.exhaust.view' } },
      { path: 'facility/fresh-air', name: 'FreshAirTopology', component: () => import('@/views/FacilityTopology.vue'), props: { systemType: 'FRESH_AIR' }, meta: { title: '补风机拓扑管理', permission:'facility.fresh_air.view' } },
      { path: 'exception', name: 'DataException', component: () => import('@/views/DataException.vue'), meta: { title: '异常中心', permission:'exception.view' } },
      { path: 'inspection/dashboard', name: 'InspectionDashboard', component: () => import('@/views/InspectionDashboard.vue'), meta: { title: '巡检数据大屏', permission:'inspection.dashboard.view' } },
      { path: 'inspection/tasks', name: 'InspectionTasks', component: () => import('@/views/InspectionTasks.vue'), meta: { title: '巡检任务', permission:'inspection.task.view' } },
      { path: 'calendar', name: 'CalendarView', component: () => import('@/views/CalendarView.vue'), meta: { title: '任务日历', permission:'calendar.view' } },
      { path: 'calendar/plans', name: 'CalendarPlans', component: () => import('@/views/CalendarPlans.vue'), meta: { title: '日历计划', permission:'calendar.view' } },
      { path: 'inspection/issues', name: 'InspectionIssues', component: () => import('@/views/InspectionIssues.vue'), meta: { title: '巡检问题整改', permission:'inspection.issue.manage' } },
      { path: 'inspection/config', name: 'InspectionManagement', component: () => import('@/views/InspectionManagement.vue'), meta: { title: '巡检配置', permission:'inspection.plan.manage' } },
      { path: 'inspection/equipment', name: 'InspectionEquipment', component: () => import('@/views/InspectionEquipment.vue'), meta: { title: '设施设备台账', permission:'inspection.equipment.view' } },
      { path: 'inspection/categories', name: 'InspectionCategories', component: () => import('@/views/InspectionCategories.vue'), meta: { title: '设施设备分类', permission:'inspection.category.manage' } },
      { path: 'inspection/equipment/:token', name: 'InspectionEquipmentScan', component: () => import('@/views/InspectionEquipmentScan.vue'), meta: { title: '扫码巡检', permission:'inspection.equipment.view' } },
      { path: 'access/dashboard', name: 'AccessDashboard', component: () => import('@/views/AccessControl.vue'), props: { section: 'dashboard' }, meta: { title: '门禁数据概览', permission:'access.dashboard.view' } },
      { path: 'access/self', name: 'AccessSelf', component: () => import('@/views/AccessControl.vue'), props: { section: 'self' }, meta: { title: '我的门禁', permission:'access.self.view' } },
      { path: 'access/devices', name: 'AccessDevices', component: () => import('@/views/AccessControl.vue'), props: { section: 'devices' }, meta: { title: '门禁设备', permission:'access.device.view' } },
      { path: 'access/persons', name: 'AccessPersons', component: () => import('@/views/AccessControl.vue'), props: { section: 'persons' }, meta: { title: '长期人员', permission:'access.person.view' } },
      { path: 'access/visitors', name: 'AccessVisitors', component: () => import('@/views/AccessControl.vue'), props: { section: 'visitors' }, meta: { title: '访客预约', permission:'visitor.view.own' } },
      { path: 'access/events', name: 'AccessEvents', component: () => import('@/views/AccessControl.vue'), props: { section: 'events' }, meta: { title: '通行记录', permission:'access.event.view.self' } },
      { path: 'access/reviews', name: 'AccessReviews', component: () => import('@/views/AccessControl.vue'), props: { section: 'reviews' }, meta: { title: '人员复核', permission:'access.person.review' } },
      { path: 'operation/merchant-responsibilities', name: 'OperationMerchantResponsibility', component: () => import('@/views/OperationMerchantResponsibility.vue'), meta: { title: '责任商管管理', permission:'operation.merchant.view' } },
      { path: 'operation/dashboard', name: 'OperationDashboard', component: () => import('@/views/OperationDashboard.vue'), meta: { title: '运营日清总览', permission:'operation.dashboard.view' } },
      { path: 'operation/clearances', name: 'OperationClearance', component: () => import('@/views/OperationClearance.vue'), meta: { title: '商户日清记录', permission:'operation.clearance.view' } },
      { path: 'operation/clearance-templates', name: 'OperationClearanceTemplate', component: () => import('@/views/OperationClearanceTemplate.vue'), meta: { title: '日清表单模板', permission:'operation.clearance.template.view' } },
      { path: 'operation/property-inspections', name: 'OperationPropertyInspection', component: () => import('@/views/OperationPropertyInspection.vue'), meta: { title: '物业清场检查', permission:'operation.property.view' } },
      { path: 'operation/violation-items', name: 'OperationViolationItem', component: () => import('@/views/OperationViolationItem.vue'), meta: { title: '违规项目管理', permission:'operation.violation.view' } },
      { path: 'operation/accountability', name: 'OperationAccountability', component: () => import('@/views/OperationAccountability.vue'), meta: { title: '追责管理', permission:'operation.accountability.view' } },
      { path: 'patrol/points', name: 'PatrolPoints', component: () => import('@/views/PatrolPoints.vue'), meta: { title: '物业巡场点位', permission:'patrol.config' } },
      { path: 'patrol/departments', name: 'PatrolDepartments', component: () => import('@/views/PatrolDepartments.vue'), meta: { title: '整改部门', permission:'patrol.config' } },
      { path: 'patrol/duties', name: 'PatrolDuties', component: () => import('@/views/PatrolDuties.vue'), meta: { title: '值班排班', permission:'patrol.config' } },
      { path: 'patrol/categories', name: 'PatrolCategories', component: () => import('@/views/PatrolCategories.vue'), meta: { title: '分类字典', permission:'patrol.config' } },
      { path: 'patrol/issues', name: 'PatrolIssues', component: () => import('@/views/PatrolIssues.vue'), meta: { title: '物业巡场问题', permission:'patrol.issue.view' } },
      { path: 'patrol/submissions', name: 'PatrolSubmissions', component: () => import('@/views/PatrolSubmissions.vue'), meta: { title: '物业巡场记录', permission:'patrol.issue.view' } },
      { path: 'ops-patrol/depts', name: 'OpsPatrolDepts', component: () => import('@/views/OpsPatrolDepts.vue'), meta: { title: '处室与群配置', permission:'ops.patrol.report' } },
      { path: 'ops-patrol/slots', name: 'OpsPatrolSlots', component: () => import('@/views/OpsPatrolSlots.vue'), meta: { title: '时段设置', permission:'ops.patrol.report' } },
      { path: 'ops-patrol/items', name: 'OpsPatrolItems', component: () => import('@/views/OpsPatrolItems.vue'), meta: { title: '检查项库', permission:'ops.patrol.report' } },
      { path: 'ops-patrol/duties', name: 'OpsPatrolDuties', component: () => import('@/views/OpsPatrolDuties.vue'), meta: { title: '干部排班', permission:'ops.patrol.report' } },
      { path: 'ops-patrol/tasks', name: 'OpsPatrolTasks', component: () => import('@/views/OpsPatrolTasks.vue'), meta: { title: '任务看板', permission:'ops.patrol.report' } },
      { path: 'ops-patrol/issues', name: 'OpsPatrolIssues', component: () => import('@/views/OpsPatrolIssues.vue'), meta: { title: '营运问题', permission:'ops.patrol.report' } },
      { path: 'ops-patrol/handovers', name: 'OpsPatrolHandovers', component: () => import('@/views/OpsPatrolHandovers.vue'), meta: { title: '交接记录', permission:'ops.patrol.report' } },
      { path: 'ops-patrol/reports', name: 'OpsPatrolReports', component: () => import('@/views/OpsPatrolReports.vue'), meta: { title: '履职报表', permission:'ops.patrol.report' } },
      { path: 'merchant', name: 'Merchant', component: () => import('@/views/Merchant.vue'), meta: { title: '商户账户管理', permission:'merchant.menu' } },
      { path: 'stall', name: 'Stall', component: () => import('@/views/Stall.vue'), meta: { title: '铺位管理', permission:'stall.menu' } },
      { path: 'stall/:id/engineering', name: 'StallEngineering', component: () => import('@/views/StallEngineering.vue'), meta: { title: '铺位工程资料', permission:'stall.engineering.view' } },
      { path: 'stall-device', name: 'StallDevice', component: () => import('@/views/StallDevice.vue'), meta: { title: '设备绑定', permission:'metering.menu' } },
      { path: 'merchant-power/devices', name: 'MerchantPowerDevices', component: () => import('@/views/MerchantPowerDevices.vue'), meta: { title: '商户用电设备台账', permission:'merchant.power.view' } },
      { path: 'system/user', name: 'SystemUser', component: () => import('@/views/SystemUser.vue'), meta: { title: '用户与权限', permission:'system.user.view' } },
      { path: 'system/organization', name: 'Organization', component: () => import('@/views/Organization.vue'), meta: { title: '组织架构', permission:'system.dept.view' } },
      { path: 'system/dictionary', name: 'BusinessDictionary', component: () => import('@/views/BusinessDictionary.vue'), meta: { title: '基础字典', permission:'system.dictionary.view' } },
      { path: 'system/webhook', name: 'WebhookConfig', component: () => import('@/views/WebhookConfig.vue'), meta: { title: 'Webhook 通知', permission:'system.webhook.view' } },
      { path: 'system/audit', name: 'AuditLog', component: () => import('@/views/AuditLog.vue'), meta: { title: '操作审计', permission:'system.audit.view' } },
      { path: 'system/migration', name: 'SystemMigration', component: () => import('@/views/SystemMigration.vue'), meta: { title: '数据迁移', permission:'system.migration.manage' } },
      // 二维码巡检（仓库 / 联合巡检）
      { path: 'qr-inspection/templates', name: 'QrInspectionTemplateConfig', component: () => import('@/views/QrInspectionTemplateConfig.vue'), meta: { title: '巡检模板配置', permission:'qr.inspection.config' } },
      { path: 'qr-inspection/plans', name: 'QrInspectionPlans', component: () => import('@/views/QrInspectionPlans.vue'), meta: { title: '巡检计划管理', permission:'qr.inspection.plan.manage' } },
      { path: 'qr-inspection/joint-tasks', name: 'QrInspectionJointTasks', component: () => import('@/views/QrInspectionJointTasks.vue'), meta: { title: '联合巡检', permission:'qr.inspection.view' } },
      { path: 'qr-inspection/report', name: 'QrInspectionReport', component: () => import('@/views/QrInspectionReport.vue'), meta: { title: '巡检汇总报告', permission:'qr.inspection.view' } },
      { path: 'qr-inspection/records', name: 'QrInspectionRecords', component: () => import('@/views/QrInspectionRecords.vue'), meta: { title: '巡检记录管理', permission:'qr.inspection.view' } },
      // 服务管理（客诉管理）
      { path: 'complaints', name: 'ComplaintList', component: () => import('@/views/ComplaintList.vue'), meta: { title: '客诉管理', permission:'complaint.view' } },
      { path: 'complaints/dashboard', name: 'ComplaintDashboard', component: () => import('@/views/ComplaintDashboard.vue'), meta: { title: '客诉数据报表', permission:'complaint.stats.view' } },
      { path: 'complaints/staff', name: 'ComplaintStaff', component: () => import('@/views/ComplaintStaff.vue'), meta: { title: '客诉人员名单', permission:'complaint.staff.manage' } },
      // 二维码批量导出 / 商管自助下载
      { path: 'qr-batch-export', name: 'QrBatchExport', component: () => import('@/views/QrBatchExport.vue'), meta: { title: '二维码批量导出', permission:'stall.qr.batch.view' } },
      { path: 'qr-self-service', name: 'QrSelfService', component: () => import('@/views/MyQrSelfService.vue'), meta: { title: '我的二维码', permission:'stall.qr.self.view' } },
      // 报修管理
      { path: 'repair/dashboard', name: 'RepairDashboard', component: () => import('@/views/repair/RepairDashboard.vue'), meta: { title: '维修工作台', permission:'repair.view' } },
      { path: 'repair/tickets', name: 'RepairTickets', component: () => import('@/views/repair/RepairTickets.vue'), meta: { title: '报修工单', permission:'repair.view' } },
      { path: 'repair/engineering', name: 'RepairEngineering', component: () => import('@/views/repair/RepairEngineering.vue'), meta: { title: '工程跟进', permission:'repair.engineering.view' } },
      { path: 'repair/stats', name: 'RepairStats', component: () => import('@/views/repair/RepairStats.vue'), meta: { title: '维修数据仪表盘', permission:'repair.stats.view' } },
      { path: 'repair/config', name: 'RepairConfig', component: () => import('@/views/repair/RepairConfig.vue'), meta: { title: '报修配置', permission:'repair.config.view' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.afterEach((to) => {
  const pageTitle = typeof to.meta.title === 'string' ? to.meta.title : ''
  document.title = pageTitle ? `${pageTitle} - 万悦城后勤管理系统` : '万悦城后勤管理系统'
})

router.beforeEach(async (to, _from, next) => {
  const userStore = useUserStore()
  if (to.meta.public) {
    const identityPermission = to.meta.identityPermission as string | undefined
    if (!identityPermission) return next()
    // 公开页允许匿名访问；已登录（含设备长期登录态）时按角色/部门校验使用范围
    const current = await userStore.restoreSession()
    if (!current) return next()
    if (!userStore.hasPermission(identityPermission)) {
      ElMessage.warning('您所属部门无权使用该功能，请联系管理员')
      return next('/no-permission')
    }
    return next()
  }
  if (!userStore.token) return next({ name: 'Login', query: { redirect: to.fullPath } })
  try { await userStore.fetchMe() } catch { userStore.logout(); return next({ name: 'Login' }) }
  const permission=to.meta.permission as string|undefined
  if(permission&&!userStore.hasPermission(permission)){
    const fallback = firstAccessiblePath(c => userStore.hasPermission(c))
    if (to.redirectedFrom?.path === '/') return next(fallback)
    ElMessage.warning('您当前的角色或部门没有访问该功能的权限')
    if (fallback === to.path) return next('/no-permission')
    return next(fallback)
  }
  next()
})

export default router
