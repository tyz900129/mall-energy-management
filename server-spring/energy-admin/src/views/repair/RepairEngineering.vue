<template>
  <div class="repair-engineering">
    <el-card shadow="never">
      <template #header>
        <div class="title">
          <span>工程跟进（{{ list.length }} 单）</span>
          <el-button link type="primary" @click="load">刷新</el-button>
        </div>
      </template>

      <div v-loading="loading">
        <div v-if="!loading && !list.length" class="empty">暂无工程跟进工单</div>
        <div v-for="t in list" :key="t.id" class="ticket">
          <div class="row1">
            <span class="no">#{{ t.ticketNo }}</span>
            <el-tag type="warning" size="small">工程跟进中</el-tag>
          </div>
          <div class="loc">{{ t.floorName || '' }} {{ t.locationText || '' }}</div>
          <div class="desc">{{ t.title }}</div>
          <div class="desc2">{{ t.description }}</div>
          <div class="meta">
            <span>移交时间 {{ t.updatedAt }}</span>
            <span v-if="t.resolution">{{ t.resolution }}</span>
          </div>
          <el-button type="primary" size="small" style="margin-top: 8px" @click="openClose(t)">提交处置结果</el-button>
        </div>
      </div>
    </el-card>

    <RepairCloseDialog
      v-model="closeDialog"
      title="工程处置结果"
      :options="engOptions"
      :loading="submitting"
      @submit="submitClose"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { repairApi } from '@/api/repair'
import RepairCloseDialog from './RepairCloseDialog.vue'

const loading = ref(false)
const list = ref<any[]>([])
const closeDialog = ref(false)
const submitting = ref(false)
const current = ref<any>(null)

const engOptions = [
  { label: '已完成维修', value: 'DONE' },
  { label: '不在服务范围，已沟通商户自行处理', value: 'OUT_OF_SCOPE' },
]

async function load() {
  loading.value = true
  try {
    list.value = await repairApi.engineering()
  } catch { /* silent */ } finally {
    loading.value = false
  }
}

function openClose(t: any) {
  current.value = t
  closeDialog.value = true
}

async function submitClose(payload: { resolutionType: string; resolution: string }) {
  if (!current.value) return
  submitting.value = true
  try {
    await repairApi.engineeringClose(current.value.id, {
      resolutionType: payload.resolutionType,
      resolution: payload.resolution,
      closePhotoUrls: [],
    })
    ElMessage.success('已提交处置结果')
    closeDialog.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '提交失败')
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.repair-engineering { max-width: 720px; margin: 0 auto; padding: 16px; }
.title { display: flex; justify-content: space-between; align-items: center; font-size: 16px; font-weight: 600; }
.empty { text-align: center; color: #909399; font-size: 13px; padding: 32px 0; }
.ticket { padding: 12px 0; border-bottom: 1px solid #ebeef5; }
.ticket:last-child { border-bottom: none; }
.row1 { display: flex; justify-content: space-between; align-items: center; }
.no { font-size: 13px; color: #409eff; font-weight: 600; }
.loc { font-size: 13px; color: #606266; margin-top: 6px; }
.desc { font-size: 14px; color: #303133; margin-top: 4px; }
.desc2 { font-size: 13px; color: #909399; margin-top: 4px; }
.meta { display: flex; justify-content: space-between; font-size: 12px; color: #909399; margin-top: 6px; }
</style>
