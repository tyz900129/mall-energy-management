<template>
  <div class="repair-status">
    <el-card shadow="never">
      <template #header>
        <div class="title">🛠️ 报修进度查询</div>
      </template>

      <el-form :inline="true" class="track-form" @submit.prevent="doTrack">
        <el-form-item label="工单号">
          <el-input v-model="trackNo" placeholder="请输入工单号" clearable style="width: 190px" />
        </el-form-item>
        <el-form-item label="手机后4位">
          <el-input v-model="phoneLast4" maxlength="4" clearable style="width: 110px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="tracking" @click="doTrack">查询</el-button>
        </el-form-item>
      </el-form>

      <template v-if="myTrack">
        <el-alert type="success" :closable="false" style="margin-bottom: 12px">
          <template #title>
            工单 #{{ myTrack.ticketNo }} · {{ statusText(myTrack.status) }}
            <span v-if="myTrack.queuePosition"> · 当前排第 {{ myTrack.queuePosition }} 位</span>
            <span v-if="myTrack.assigneeMasked"> · 维修员 {{ myTrack.assigneeMasked }}</span>
          </template>
        </el-alert>
        <el-timeline v-if="myTrack.timeline && myTrack.timeline.length" class="timeline">
          <el-timeline-item v-for="(x, i) in myTrack.timeline" :key="i" :timestamp="x.time">
            {{ actionText(x.action, x.status) }}<span v-if="x.operatorMasked"> · {{ x.operatorMasked }}</span>
          </el-timeline-item>
        </el-timeline>
      </template>
      <el-empty v-else description="输入工单号和手机号后 4 位查询进度" :image-size="80" />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import { repairApi } from '@/api/repair'

const route = useRoute()
const trackNo = ref((route.query.ticketNo as string) || '')
const phoneLast4 = ref((route.query.phoneLast4 as string) || '')
const myTrack = ref<any>(null)
const tracking = ref(false)

async function doTrack() {
  if (!trackNo.value.trim()) { ElMessage.warning('请输入工单号'); return }
  if (phoneLast4.value.trim().length !== 4) { ElMessage.warning('请输入手机号后 4 位'); return }
  tracking.value = true
  try {
    myTrack.value = await repairApi.track({
      ticketNo: trackNo.value.trim(),
      phoneLast4: phoneLast4.value.trim(),
    })
  } catch (e: any) {
    myTrack.value = null
    ElMessage.error(e?.message || '查询失败，请核对工单号和手机号')
  } finally {
    tracking.value = false
  }
}

function statusText(s: string) {
  return ({ pending: '待抢单', assigned: '已分配', accepted: '已接单', processing: '处理中', closed: '已完成' } as any)[s] || s
}

function actionText(action: string, status?: string) {
  const map: any = {
    submit: '提交报修', claim: '维修员接单', assign: '派单', accept: '确认接单',
    start: '开始处理', arrive: '到场签到', close: '维修完成', reject: '驳回重派',
  }
  return map[action] || statusText(status || '')
}

onMounted(() => {
  if (trackNo.value && phoneLast4.value) doTrack()
})
</script>

<style scoped>
.repair-status { max-width: 640px; margin: 0 auto; padding: 16px; }
.title { font-size: 16px; font-weight: 600; }
.track-form { margin-bottom: 8px; }
.timeline { padding-left: 4px; }
</style>
