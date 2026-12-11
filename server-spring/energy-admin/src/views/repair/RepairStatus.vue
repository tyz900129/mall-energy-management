<template>
  <div class="my-repair">
    <el-card shadow="never">
      <template #header>
        <div class="title">
          <span>我的报修</span>
          <div>
            <el-button link type="primary" @click="load">刷新</el-button>
            <el-button link type="primary" @click="router.push('/repair/submit')">去报修 ›</el-button>
          </div>
        </div>
      </template>

      <div v-loading="loading">
        <div v-if="!loading && !list.length" class="empty">还没有报修记录</div>
        <div v-for="t in list" :key="t.id" class="ticket" @click="open(t)">
          <div class="row1">
            <span class="no">#{{ t.ticketNo }}</span>
            <el-tag :type="statusType(t.status)" size="small">{{ statusText(t.status) }}</el-tag>
          </div>
          <div class="loc">{{ t.floorName || '' }} {{ t.locationText || '' }}</div>
          <div class="desc">{{ t.title }}</div>
          <div class="meta">
            <span>{{ t.createdAt }}</span>
            <span v-if="t.closedAt">完成于 {{ t.closedAt }}</span>
          </div>
        </div>
      </div>
    </el-card>

    <el-drawer v-model="drawer" :title="`工单 #${current?.ticketNo}`" :size="isMobile ? '100%' : '40%'">
      <el-descriptions v-if="current" :column="1" border>
        <el-descriptions-item label="状态">
          <el-tag :type="statusType(current.status)">{{ statusText(current.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="位置">{{ current.floorName }} {{ current.locationText }}</el-descriptions-item>
        <el-descriptions-item label="问题">{{ current.title }}</el-descriptions-item>
        <el-descriptions-item label="描述">{{ current.description }}</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ current.createdAt }}</el-descriptions-item>
        <el-descriptions-item v-if="current.acceptedAt" label="接单时间">{{ current.acceptedAt }}</el-descriptions-item>
        <el-descriptions-item v-if="current.arrivedAt" label="到场时间">{{ current.arrivedAt }}</el-descriptions-item>
        <el-descriptions-item v-if="current.startedAt" label="开始处理">{{ current.startedAt }}</el-descriptions-item>
        <el-descriptions-item v-if="current.closedAt" label="完成时间">{{ current.closedAt }}</el-descriptions-item>
        <el-descriptions-item v-if="current.resolutionType" label="处置结果">{{ resolutionText(current.resolutionType) }}</el-descriptions-item>
        <el-descriptions-item v-if="current.resolution" label="处理说明">{{ current.resolution }}</el-descriptions-item>
      </el-descriptions>
      <div v-if="current && current.dangerFlag" class="danger-tip">该工单涉及危险场景，请勿自行处理，等待专业人员到场。</div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { repairApi } from '@/api/repair'
import { useIsMobile } from '@/composables/useIsMobile'

const router = useRouter()
const isMobile = useIsMobile()
const loading = ref(false)
const list = ref<any[]>([])
const drawer = ref(false)
const current = ref<any>(null)

async function load() {
  loading.value = true
  try {
    list.value = await repairApi.myTickets()
  } catch { /* silent */ } finally {
    loading.value = false
  }
}

function open(t: any) {
  current.value = t
  drawer.value = true
}

function statusText(s: string) {
  return ({ pending: '待接单', assigned: '已分配', accepted: '已接单', processing: '处理中', engineering: '工程跟进中', closed: '已完成' } as any)[s] || s
}
function resolutionText(t: string) {
  return ({ DONE: '已完成维修', OUT_OF_SCOPE: '不在服务范围，已沟通商户自行处理', TRANSFER_ENGINEERING: '已移交工程维修跟进' } as any)[t] || t
}
function statusType(s: string): 'primary' | 'success' | 'warning' | 'info' | 'danger' {
  return ({ pending: 'warning', assigned: 'primary', accepted: 'success', processing: 'warning', engineering: 'danger', closed: 'info' } as const)[s] || 'info'
}

onMounted(load)
</script>

<style scoped>
.my-repair { max-width: 640px; margin: 0 auto; padding: 16px; }
.title { display: flex; justify-content: space-between; align-items: center; font-size: 16px; font-weight: 600; }
.empty { text-align: center; color: #909399; font-size: 13px; padding: 32px 0; }
.ticket { padding: 12px 0; border-bottom: 1px solid #ebeef5; cursor: pointer; }
.ticket:last-child { border-bottom: none; }
.row1 { display: flex; justify-content: space-between; align-items: center; }
.no { font-size: 13px; color: #409eff; font-weight: 600; }
.loc { font-size: 13px; color: #606266; margin-top: 6px; }
.desc { font-size: 14px; color: #303133; margin-top: 4px; }
.meta { display: flex; justify-content: space-between; font-size: 12px; color: #909399; margin-top: 6px; }
.danger-tip { margin-top: 16px; color: #f56c6c; font-size: 13px; }
</style>
