<template>
  <div class="repair-status">
    <el-card shadow="never">
      <template #header>
        <div class="title">
          <span>🛠️ 报修进度与排队</span>
          <span class="refresh">{{ secondsAgo }} 秒前更新</span>
        </div>
      </template>

      <!-- 查询自己的工单 -->
      <el-form :inline="true" class="track-form" @submit.prevent="doTrack">
        <el-form-item label="工单号">
          <el-input v-model="trackNo" placeholder="请输入工单号" clearable style="width: 190px" />
        </el-form-item>
        <el-form-item label="手机后4位">
          <el-input v-model="phoneLast4" maxlength="4" clearable style="width: 110px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="tracking" @click="doTrack">查询我的进度</el-button>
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
        <el-divider />
      </template>

      <!-- 实时排队看板 -->
      <el-row :gutter="12" class="stats">
        <el-col :span="8">
          <div class="stat"><b>{{ board.waitingCount || 0 }}</b><span>待维修</span></div>
        </el-col>
        <el-col :span="8">
          <div class="stat"><b>{{ board.processingCount || 0 }}</b><span>处理中</span></div>
        </el-col>
        <el-col :span="8">
          <div class="stat"><b>{{ onlineCount }}</b><span>在岗维修</span></div>
        </el-col>
      </el-row>

      <div class="section-title">待维修队列（按提交先后）</div>
      <div v-if="board.waiting && board.waiting.length" class="queue">
        <span
          v-for="(w, i) in board.waiting"
          :key="w.ticketNo"
          class="queue-item"
          :class="{ mine: myTrack && w.ticketNo === myTrack.ticketNo }"
        >
          {{ i + 1 }}. #{{ w.ticketNo }}<em>{{ w.waitingMin }}′</em>
        </span>
      </div>
      <el-empty v-else description="暂无待维修工单" :image-size="60" />

      <div class="section-title">在岗维修工处理中</div>
      <div v-if="board.processing && board.processing.length" class="processing">
        <div v-for="p in board.processing" :key="p.ticketNo" class="proc-item">
          <span class="who">{{ p.assigneeMasked || '维修员' }}</span>
          <span class="arrow">→</span>
          <span class="no">#{{ p.ticketNo }}</span>
        </div>
      </div>
      <el-empty v-else description="暂无处理中工单" :image-size="60" />

      <div class="tip">排队数据每 5 秒自动刷新，仅供现场参考。</div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import { repairApi } from '@/api/repair'

const route = useRoute()
const board = ref<any>({})
const trackNo = ref((route.query.ticketNo as string) || '')
const phoneLast4 = ref((route.query.phoneLast4 as string) || '')
const myTrack = ref<any>(null)
const tracking = ref(false)
const secondsAgo = ref(0)

const onlineCount = computed(() => {
  const set = new Set<string>()
  ;(board.value.processing || []).forEach((p: any) => { if (p.assigneeMasked) set.add(p.assigneeMasked) })
  return set.size
})

let pollTimer: any = null
let tickTimer: any = null
let lastLoadedAt = 0

async function loadBoard() {
  try {
    board.value = await repairApi.board()
    lastLoadedAt = Date.now()
    secondsAgo.value = 0
  } catch { /* silent */ }
}

function startPolling() {
  loadBoard()
  pollTimer = setInterval(() => {
    if (document.visibilityState === 'visible') loadBoard()
  }, 5000)
  tickTimer = setInterval(() => {
    if (lastLoadedAt) secondsAgo.value = Math.floor((Date.now() - lastLoadedAt) / 1000)
  }, 1000)
}

function stopPolling() {
  if (pollTimer) clearInterval(pollTimer)
  if (tickTimer) clearInterval(tickTimer)
}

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
  startPolling()
  if (trackNo.value && phoneLast4.value) doTrack()
})
onUnmounted(stopPolling)
</script>

<style scoped>
.repair-status { max-width: 720px; margin: 0 auto; padding: 16px; }
.title { display: flex; justify-content: space-between; align-items: center; font-size: 16px; font-weight: 600; }
.refresh { font-size: 12px; color: #909399; font-weight: 400; }
.track-form { margin-bottom: 4px; }
.timeline { padding-left: 4px; }
.stats { margin: 8px 0 16px; }
.stat { background: #f5f7fa; border-radius: 6px; padding: 12px 0; text-align: center; }
.stat b { display: block; font-size: 24px; color: #303133; }
.stat span { font-size: 12px; color: #909399; }
.section-title { font-size: 14px; font-weight: 600; margin: 16px 0 8px; }
.queue { display: flex; flex-wrap: wrap; gap: 8px; }
.queue-item { font-size: 13px; padding: 6px 10px; background: #f5f7fa; border-radius: 16px; color: #303133; }
.queue-item em { font-style: normal; color: #e6a23c; margin-left: 6px; font-size: 12px; }
.queue-item.mine { background: #ecf5ff; color: #409eff; border: 1px solid #b3d8ff; }
.processing { display: flex; flex-direction: column; gap: 8px; }
.proc-item { display: flex; align-items: center; gap: 8px; padding: 10px 12px; background: #f5f7fa; border-radius: 6px; }
.proc-item .who { font-weight: 600; color: #303133; }
.proc-item .arrow { color: #c0c4cc; }
.proc-item .no { color: #409eff; }
.tip { margin-top: 16px; font-size: 12px; color: #909399; text-align: center; }
</style>
