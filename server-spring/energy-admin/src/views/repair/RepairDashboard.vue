<template>
  <div class="repair-dashboard">
    <el-row :gutter="16" class="stats-row">
      <el-col :span="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value" style="color: #e6a23c">{{ stats.pendingCount || 0 }}</div>
          <div class="stat-label">待抢单</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value" style="color: #409eff">{{ stats.activeCount || 0 }}</div>
          <div class="stat-label">处理中</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value" style="color: #67c23a">{{ stats.todayClosedCount || 0 }}</div>
          <div class="stat-label">今日已完成</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-value">{{ stats.avgDurationMin || 0 }}min</div>
          <div class="stat-label">平均响应</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 我的任务 -->
    <el-card shadow="never" class="section">
      <template #header>
        <span>🧰 我的任务（进行中 {{ myTasks.active?.length || 0 }} 单，今日完成 {{ myTasks.closedToday?.length || 0 }} 单）</span>
      </template>
      <el-empty v-if="!myTasks.active?.length" description="暂无进行中的任务，去待抢单池接一单吧" />
      <div v-else class="ticket-grid">
        <div v-for="t in myTasks.active" :key="t.id" class="ticket-card" :class="{ danger: t.dangerFlag }">
          <div class="ticket-no">#{{ t.ticketNo }}</div>
          <div class="ticket-loc">{{ t.floorName || '' }} {{ t.locationText || '' }}</div>
          <div class="ticket-desc">{{ t.title }}</div>
          <div class="ticket-meta">
            <el-tag size="small" :type="t.status === 'processing' ? 'warning' : 'success'">{{ statusText(t.status) }}</el-tag>
            <span>{{ t.acceptedAt }}</span>
          </div>
          <div class="ticket-actions">
            <el-button v-if="t.status === 'accepted'" size="small" type="primary" @click="startTask(t)">开始处理</el-button>
            <el-button v-if="t.status === 'accepted' || t.status === 'processing'" size="small" type="success" @click="closeTask(t)">完成</el-button>
            <el-button size="small" type="danger" plain @click="rejectTask(t)">驳回</el-button>
          </div>
        </div>
      </div>
    </el-card>

    <!-- 待抢单池 -->
    <el-card shadow="never" class="section">
      <template #header>
        <span>🟢 待抢单池（谁有空谁接）</span>
      </template>
      <el-empty v-if="!pendingTickets.length" description="暂无待抢单" />
      <div v-else class="ticket-grid">
        <div v-for="t in pendingTickets" :key="t.id" class="ticket-card" :class="{ danger: t.dangerFlag }">
          <div class="ticket-no">#{{ t.ticketNo }}</div>
          <div class="ticket-loc">{{ t.floorName || '' }} {{ t.locationText || '' }}</div>
          <div class="ticket-desc">{{ t.title }}</div>
          <div class="ticket-meta">
            <span :class="{ overdue: t.waitingMin > 30 }">已等 {{ t.waitingMin }} 分钟</span>
            <el-tag v-if="t.dangerFlag" type="danger" size="small">危险</el-tag>
          </div>
          <el-button type="primary" size="small" style="width: 100%; margin-top: 8px" @click="claim(t)">
            我来接单
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 员工分组 -->
    <el-card shadow="never" class="section">
      <template #header>
        <span>👷 员工处理中</span>
      </template>
      <el-empty v-if="!byAssignee.length" description="暂无处理中工单" />
      <div v-for="g in byAssignee" :key="g.userId" class="assignee-group">
        <div class="assignee-header">
          <span>{{ g.userName }}</span>
          <el-tag size="small">{{ g.activeCount }} 单</el-tag>
        </div>
        <div class="ticket-grid">
          <div v-for="t in g.tickets" :key="t.id" class="ticket-card small">
            <div class="ticket-no">#{{ t.ticketNo }}</div>
            <div class="ticket-loc">{{ t.floorName || '' }}</div>
            <div class="ticket-desc">{{ t.title }}</div>
            <div class="ticket-meta">
              <el-tag size="small" :type="t.status === 'processing' ? 'warning' : 'info'">
                {{ statusText(t.status) }}
              </el-tag>
              <span :class="{ overdue: t.elapsedMin > 60 }">{{ t.elapsedMin }} 分钟</span>
            </div>
          </div>
        </div>
      </div>
    </el-card>

    <RepairCloseDialog
      v-model="closeDialog"
      title="完成工单"
      :loading="closing"
      @submit="submitClose"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { repairApi } from '@/api/repair'
import RepairCloseDialog from './RepairCloseDialog.vue'

const stats = reactive<any>({})
const pendingTickets = ref<any[]>([])
const byAssignee = ref<any[]>([])
const myTasks = reactive<any>({ active: [], closedToday: [] })

function statusText(s: string) {
  return { accepted: '已接单', processing: '处理中' }[s] || s
}

async function load() {
  try {
    const data = await repairApi.dashboard()
    Object.assign(stats, data.stats || {})
    pendingTickets.value = data.pendingTickets || []
    byAssignee.value = data.byAssignee || []
  } catch { /* silent */ }
  try {
    const mine = await repairApi.myTasks()
    myTasks.active = mine.active || []
    myTasks.closedToday = mine.closedToday || []
  } catch { /* silent */ }
}

async function startTask(t: any) {
  try {
    await repairApi.start(t.id)
    ElMessage.success('已开始处理（视为到场）')
    load()
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
  }
}

const closeDialog = ref(false)
const closing = ref(false)
const closeTarget = ref<any>(null)

function closeTask(t: any) {
  closeTarget.value = t
  closeDialog.value = true
}

async function submitClose(payload: { resolutionType: string; resolution: string }) {
  if (!closeTarget.value) return
  closing.value = true
  try {
    await repairApi.close(closeTarget.value.id, {
      resolutionType: payload.resolutionType,
      resolution: payload.resolution,
      closePhotoUrls: [],
    })
    ElMessage.success(payload.resolutionType === 'TRANSFER_ENGINEERING' ? '已移交工程跟进' : '处置结果已提交')
    closeDialog.value = false
    load()
  } catch (e: any) {
    ElMessage.error(e?.message || '提交失败')
  } finally {
    closing.value = false
  }
}

async function rejectTask(t: any) {
  try {
    const { value } = await ElMessageBox.prompt('请输入驳回原因（可留空）', '驳回工单', {
      inputPlaceholder: '如：位置描述不清、重复报修',
      confirmButtonText: '确定驳回',
      cancelButtonText: '取消',
    })
    await repairApi.reject(t.id, { reason: value || '' })
    ElMessage.success('已驳回，工单回到待抢单')
    load()
  } catch (e: any) {
    if (e === 'cancel' || e === 'close') return
    ElMessage.error(e?.message || '驳回失败')
  }
}

async function claim(t: any) {
  try {
    await repairApi.claim(t.id)
    ElMessage.success('接单成功')
    load()
  } catch (e: any) {
    ElMessage.error(e?.message || '这单刚被别人接了')
  }
}

onMounted(load)
setInterval(load, 30000)
</script>

<style scoped>
.stats-row { margin-bottom: 16px; }
.stat-card { text-align: center; }
.stat-value { font-size: 28px; font-weight: 700; }
.stat-label { color: #909399; font-size: 13px; margin-top: 4px; }
.section { margin-bottom: 16px; }
.ticket-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 12px; }
.ticket-card { padding: 12px; border: 1px solid #e4e7ed; border-radius: 6px; }
.ticket-card.danger { border-color: #f56c6c; background: #fef0f0; }
.ticket-card.small { padding: 10px; }
.ticket-no { font-weight: 600; font-size: 13px; color: #409eff; }
.ticket-loc { font-size: 13px; color: #606266; margin-top: 4px; }
.ticket-desc { font-size: 13px; margin-top: 4px; }
.ticket-meta { display: flex; justify-content: space-between; margin-top: 8px; font-size: 12px; color: #909399; }
.overdue { color: #f56c6c; font-weight: 600; }
.ticket-actions { display: flex; gap: 8px; margin-top: 8px; }
.ticket-actions .el-button { margin-left: 0; flex: 1; }
.assignee-group { margin-bottom: 16px; }
.assignee-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; font-weight: 600; }
</style>
