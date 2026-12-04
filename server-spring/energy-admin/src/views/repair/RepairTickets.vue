<template>
  <div class="repair-tickets">
    <el-card shadow="never">
      <template #header>
        <div class="header">
          <span>报修工单</span>
          <div class="filters">
            <el-select v-model="query.status" placeholder="状态" clearable style="width: 120px" @change="load">
              <el-option value="pending" label="待抢单" />
              <el-option value="assigned" label="已分配" />
              <el-option value="accepted" label="已接单" />
              <el-option value="processing" label="处理中" />
              <el-option value="closed" label="已完成" />
            </el-select>
            <el-input v-model="query.keyword" placeholder="搜索编号/位置/描述" clearable style="width: 200px" @change="load" />
          </div>
        </div>
      </template>

      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="ticketNo" label="编号" width="180" />
        <el-table-column label="位置" width="160">
          <template #default="{ row }">{{ row.floorName || '' }} {{ row.locationText || '' }}</template>
        </el-table-column>
        <el-table-column prop="title" label="问题" show-overflow-tooltip />
        <el-table-column label="提交人" width="120">
          <template #default="{ row }">{{ row.submitterName }} {{ row.submitterPhone || '' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="危险" width="60">
          <template #default="{ row }">
            <el-tag v-if="row.dangerFlag" type="danger" size="small">危险</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="提交时间" width="160" />
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
            <el-button
              v-if="can('repair.accept') && !row.arrivedAt && (row.status === 'accepted' || row.status === 'processing')"
              link type="success" size="small" @click="arrive(row)"
            >签到</el-button>
            <el-button
              v-if="can('repair.reject') && row.status !== 'closed'"
              link type="danger" size="small" @click="reject(row)"
            >驳回</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
        style="margin-top: 16px; justify-content: flex-end"
      />
    </el-card>

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer" :title="`工单 #${current?.ticketNo}`" size="40%">
      <el-descriptions v-if="current" :column="1" border>
        <el-descriptions-item label="位置">{{ current.floorName }} {{ current.locationText }}</el-descriptions-item>
        <el-descriptions-item label="问题">{{ current.title }}</el-descriptions-item>
        <el-descriptions-item label="描述">{{ current.description }}</el-descriptions-item>
        <el-descriptions-item label="提交人">{{ current.submitterName }} {{ current.submitterPhone }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="statusType(current.status)">{{ statusText(current.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item v-if="current.arrivedAt" label="到场时间">{{ current.arrivedAt }}</el-descriptions-item>
        <el-descriptions-item v-if="current.resolution" label="处理结果">{{ current.resolution }}</el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { repairApi } from '@/api/repair'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const can = (code: string) => userStore.hasPermission(code)

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const drawer = ref(false)
const current = ref<any>(null)

const query = reactive({
  status: '',
  keyword: '',
  page: 1,
  size: 20,
})

function statusText(s: string) {
  return { pending: '待抢单', assigned: '已分配', accepted: '已接单', processing: '处理中', closed: '已完成' }[s] || s
}
function statusType(s: string): 'primary' | 'success' | 'warning' | 'info' | 'danger' {
  return ({ pending: 'warning', assigned: 'primary', accepted: 'success', processing: 'warning', closed: 'info' } as const)[s] || 'info'
}

async function load() {
  loading.value = true
  try {
    const data = await repairApi.tickets(query)
    list.value = data.records || []
    total.value = data.total || 0
  } catch { /* silent */ } finally {
    loading.value = false
  }
}

function showDetail(row: any) {
  current.value = row
  drawer.value = true
}

async function arrive(row: any) {
  try {
    await repairApi.arrive(row.id)
    ElMessage.success('已签到')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '签到失败')
  }
}

async function reject(row: any) {
  try {
    const { value } = await ElMessageBox.prompt('请输入驳回原因（可留空）', '驳回工单', {
      inputPlaceholder: '如：位置描述不清、重复报修',
      confirmButtonText: '确定驳回',
      cancelButtonText: '取消',
    })
    await repairApi.reject(row.id, { reason: value || '' })
    ElMessage.success('已驳回，工单回到待抢单')
    await load()
  } catch (e: any) {
    if (e === 'cancel' || e === 'close') return
    ElMessage.error(e?.message || '驳回失败')
  }
}

onMounted(load)
</script>

<style scoped>
.header { display: flex; justify-content: space-between; align-items: center; }
.filters { display: flex; gap: 8px; }
</style>
