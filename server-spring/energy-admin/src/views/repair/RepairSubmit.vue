<template>
  <div class="repair-submit">
    <el-card shadow="never">
      <template #header>
        <div class="title">
          <span class="title-left"><el-icon><Tools /></el-icon><span>我要报修</span></span>
          <el-button link type="primary" @click="router.push('/repair/status')">排队情况 ›</el-button>
        </div>
      </template>

      <!-- 实时排队卡片 -->
      <div class="queue-card">
        <div class="queue-nums">
          <div><b>{{ board.waitingCount || 0 }}</b><span>待维修</span></div>
          <div><b>{{ board.processingCount || 0 }}</b><span>处理中</span></div>
        </div>
        <div v-if="board.processing && board.processing.length" class="queue-proc">
          <span v-for="p in board.processing" :key="p.ticketNo" class="proc-chip">
            {{ p.assigneeMasked || '维修员' }} → #{{ p.ticketNo }}
          </span>
        </div>
        <div v-else class="queue-empty">当前没有维修员在处理工单</div>
      </div>

      <!-- 商户扫码带入信息 -->
      <el-alert v-if="merchantContext" type="info" :closable="false" style="margin-bottom: 16px">
        <template #title>
          📍 {{ merchantContext.floorName }} - {{ merchantContext.merchantName }}（{{ merchantContext.merchantType }}）
        </template>
      </el-alert>

      <!-- 复用现有铺位码扫码带入 -->
      <el-alert v-if="stallContext" type="success" :closable="false" style="margin-bottom: 16px">
        <template #title>
          📍 {{ stallContext.floorName }} - {{ stallContext.stallCode }} {{ stallContext.merchantName }}
        </template>
      </el-alert>
      <el-alert v-if="tokenInvalid" type="error" :closable="false" title="二维码无效或铺位已停用" style="margin-bottom: 16px" />

      <el-form :model="form" label-position="top" @submit.prevent="onSubmit">
        <el-form-item label="问题简述" required>
          <el-input v-model="form.title" placeholder="例如：B1 空调不制冷" maxlength="60" show-word-limit />
        </el-form-item>

        <el-form-item label="问题描述" required>
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="4"
            placeholder="请描述问题现象、发生时间、影响范围"
            maxlength="500"
            show-word-limit
            @input="onDescriptionInput"
          />
        </el-form-item>

        <!-- 视频推荐弹窗 -->
        <div v-if="matchedVideos.length" class="video-hint">
          <el-alert type="success" :closable="false">
            <template #title>💡 您的问题可能已有处理视频，可先尝试自助解决</template>
          </el-alert>
          <div v-for="v in matchedVideos" :key="v.id" class="video-card" :class="{ danger: v.dangerLevel === 'DANGER' }">
            <div class="video-title">
              <el-icon v-if="v.dangerLevel === 'DANGER'" color="#f56c6c"><WarningFilled /></el-icon>
              {{ v.title }}
            </div>
            <div class="video-desc">{{ v.description }}</div>
            <el-button size="small" type="primary" link @click="openVideo(v)">▶ 观看</el-button>
          </div>
        </div>

        <el-form-item label="现场照片（最多 6 张）">
          <el-upload
            :action="uploadUrl"
            list-type="picture-card"
            :file-list="fileList"
            :limit="6"
            :on-success="onUploadSuccess"
            :on-remove="onUploadRemove"
            accept="image/*"
          >
            <el-icon><Plus /></el-icon>
          </el-upload>
        </el-form-item>

        <!-- 报修人信息取登录账号，不可手填 -->
        <el-descriptions :column="2" border size="small" class="reporter">
          <el-descriptions-item label="报修人">{{ userStore.user?.displayName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="联系电话">{{ userStore.user?.phone || '未维护' }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          v-if="!userStore.user?.phone"
          type="warning" :closable="false" style="margin-bottom: 12px"
          title="账号未维护手机号，暂时无法提交报修，请联系管理员补充"
        />

        <!-- 无铺位码人员：通用入口，选楼层 + 位置 -->
        <template v-if="!merchantContext && !stallContext">
          <el-form-item label="楼层" required>
            <el-select v-model="form.floorName" placeholder="请选择楼层" filterable style="width: 100%">
              <el-option v-for="f in floors" :key="f" :value="f" :label="f" />
            </el-select>
          </el-form-item>
          <el-form-item label="位置">
            <el-select v-model="form.customLocationId" placeholder="选择公共区域位置（可空）" clearable style="width: 100%">
              <el-option
                v-for="l in locations" :key="l.id" :value="l.id"
                :label="l.floorName ? `${l.floorName} ${l.name}` : l.name"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="位置补充">
            <el-input v-model="form.locationText" placeholder="例如：室外停车场、卸货平台、卫生间" />
          </el-form-item>
        </template>

        <el-button type="primary" size="large" style="width: 100%" :loading="submitting" @click="onSubmit">
          提交报修
        </el-button>
      </el-form>
    </el-card>

    <!-- 教学视频全屏播放 + 自助解决确认 -->
    <el-dialog v-model="videoDialog" fullscreen :show-close="false" :close-on-click-modal="false" class="video-dialog">
      <div class="video-wrap">
        <video :src="currentVideo?.videoUrl" controls autoplay class="video-el" />
        <div class="video-ask">这个视频是否解决了您的问题？</div>
        <div class="video-actions">
          <el-button type="success" size="large" @click="answerVideo(true)">已解决，不用报修</el-button>
          <el-button type="primary" size="large" @click="answerVideo(false)">未解决，继续报修</el-button>
        </div>
      </div>
    </el-dialog>

    <!-- 提交成功 -->
    <el-dialog v-model="successDialog" title="提交成功" width="90%">
      <el-result icon="success" title="报修已提交" :sub-title="`工单编号：${result.ticketNo}`">
        <template #extra>
          <el-alert v-if="result.duplicateOfTicketId" type="warning" :closable="false" style="margin-bottom: 12px">
            该位置近 7 天有未完结工单，我们会优先处理您的新报修。
          </el-alert>
          <p style="color: #909399; font-size: 13px">维修人员接单后会与您电话联系。</p>
          <div class="success-actions">
            <el-button type="primary" @click="goStatus">查看排队实况</el-button>
            <el-button @click="goTrack">查询我的进度</el-button>
          </div>
        </template>
      </el-result>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue'
import { ElMessageBox, ElMessage } from 'element-plus'
import { Tools, WarningFilled, Plus } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { repairApi } from '@/api/repair'
import { operationMerchantApi } from '@/api/operation'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()

const route = useRoute()
const router = useRouter()
const uploadUrl = '/api/v1/upload?fieldCode=repair'

function goStatus() { router.push('/repair/status') }
function goTrack() {
  const phone = (userStore.user?.phone || form.submitterPhone || '').trim()
  router.push({
    path: '/repair/status',
    query: { ticketNo: result.value.ticketNo, phoneLast4: phone ? phone.slice(-4) : '' },
  })
}

const form = reactive({
  title: '',
  description: '',
  submitterName: '',
  submitterPhone: '',
  locationText: '',
  floorName: '',
  customLocationId: null as number | null,
})

// 铺位码 / 通用入口上下文
const stallToken = computed(() => (route.query.token as string) || '')
const stallContext = ref<any>(null)
const tokenInvalid = ref(false)
const floors = ref<string[]>([])
const locations = ref<any[]>([])

const fileList = ref<any[]>([])
const photoUrls = ref<string[]>([])
const matchedVideos = ref<any[]>([])
const isDanger = ref(false)
const dangerWords = ref<string[]>([])
const submitting = ref(false)
const successDialog = ref(false)
const result = ref<any>({})

// 排队卡片 + 教学视频
const board = ref<any>({})
const videoDialog = ref(false)
const currentVideo = ref<any>(null)
const promptedVideoIds = new Set<number>()
const solvedByVideo = ref(false)
let boardTimer: any = null

async function loadBoard() {
  try { board.value = await repairApi.board() } catch { /* silent */ }
}

function openVideo(v: any) {
  currentVideo.value = v
  videoDialog.value = true
}

function maybePromptVideo(videos: any[]) {
  for (const v of videos) {
    if (!promptedVideoIds.has(v.id)) {
      openVideo(v)
      return
    }
  }
}

async function answerVideo(solved: boolean) {
  const v = currentVideo.value
  if (v) {
    promptedVideoIds.add(v.id)
    try { await repairApi.videoFeedback({ videoRuleId: v.id, solved }) } catch { /* silent */ }
  }
  videoDialog.value = false
  if (solved) {
    solvedByVideo.value = true
    ElMessage.success('已记录：通过视频解决，无需报修')
  }
}

// 商户扫码上下文（从 query 带入）
const merchantContext = computed(() => {
  const { merchantId, merchantName, merchantType, floorName } = route.query
  if (!merchantId) return null
  return { merchantId, merchantName, merchantType, floorName }
})

let checkTimer: any = null
function onDescriptionInput() {
  clearTimeout(checkTimer)
  checkTimer = setTimeout(preCheck, 600)
}

async function preCheck() {
  if (!form.title && !form.description) return
  try {
    const data = await repairApi.preCheck({
      title: form.title,
      description: form.description,
    })
    matchedVideos.value = data.videos || []
    isDanger.value = data.isDanger
    dangerWords.value = data.dangerWords || []
    if (matchedVideos.value.length) maybePromptVideo(matchedVideos.value)
  } catch { /* silent */ }
}

// 手动点击视频卡片也走全屏播放

function onUploadSuccess(res: any) {
  photoUrls.value.push(res.url)
}
function onUploadRemove(_f: any, fl: any[]) {
  fileList.value = fl
  photoUrls.value = fl.map((f: any) => f.response?.url).filter(Boolean)
}

onMounted(async () => {
  if (stallToken.value) {
    try {
      stallContext.value = await operationMerchantApi.publicStall(stallToken.value)
    } catch {
      tokenInvalid.value = true
    }
    return
  }
  if (merchantContext.value) return
  // 通用入口：楼层来自预置参数（公共区域码）或下拉选择
  const presetFloor = (route.query.floor as string) || ''
  if (presetFloor) form.floorName = presetFloor
  try {
    const data = await repairApi.entryOptions()
    floors.value = data?.floors || []
    locations.value = data?.locations || []
  } catch { /* silent */ }
})

onMounted(() => {
  loadBoard()
  boardTimer = setInterval(() => {
    if (document.visibilityState === 'visible') loadBoard()
  }, 10000)
})
onUnmounted(() => { if (boardTimer) clearInterval(boardTimer) })

async function onSubmit() {
  if (!form.title.trim() || !form.description.trim()) {
    ElMessage.warning('请填写问题简述和描述')
    return
  }
  if (!userStore.user?.phone) {
    ElMessage.warning('账号未维护手机号，请联系管理员补充后再报修')
    return
  }
  if (!merchantContext.value && !stallContext.value && !form.floorName) {
    ElMessage.warning('请选择楼层')
    return
  }

  // 危险场景强制弹窗（缺陷2：前端弹窗 + 后端二次校验）
  if (isDanger.value) {
    try {
      await ElMessageBox.alert(
        `⚠️ 您描述的问题涉及【${dangerWords.value.join('、')}】等安全风险！\n\n` +
        '请立即：\n1. 切断相关电源/气源\n2. 疏散现场人员\n3. 必要时拨打 119/95598\n\n' +
        '我们已同步推送加急通知给设备课主管。',
        '安全警告',
        { confirmButtonText: '我已知晓，继续提交', type: 'error', showClose: false }
      )
    } catch {
      return
    }
  }

  submitting.value = true
  try {
    const payload = {
      ...form,
      photoUrls: photoUrls.value,
      submitterName: userStore.user?.displayName,
      submitterPhone: userStore.user?.phone,
      merchantId: merchantContext.value?.merchantId,
      floorName: stallContext.value?.floorName || merchantContext.value?.floorName || form.floorName || undefined,
      stallId: stallContext.value?.stallId
        ?? (route.query.stallId ? Number(route.query.stallId) : undefined),
      deptId: route.query.deptId ? Number(route.query.deptId) : undefined,
      customLocationId: form.customLocationId || undefined,
      submitSource: stallToken.value ? 'STALL_QR' : merchantContext.value ? 'MERCHANT_QR' : 'PUBLIC',
      dangerAcknowledged: isDanger.value,
    }
    const data = await repairApi.submit(payload)
    result.value = data
    successDialog.value = true
  } catch (e: any) {
    ElMessage.error(e?.message || '提交失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.repair-submit { max-width: 600px; margin: 0 auto; padding: 16px; }
.title { display: flex; align-items: center; justify-content: space-between; font-size: 16px; font-weight: 600; }
.title-left { display: flex; align-items: center; gap: 8px; }
.success-actions { display: flex; gap: 8px; justify-content: center; margin-top: 12px; }
.reporter { margin-bottom: 16px; }
.queue-card { background: #f5f7fa; border-radius: 8px; padding: 12px 14px; margin-bottom: 16px; }
.queue-nums { display: flex; gap: 28px; }
.queue-nums b { font-size: 22px; color: #303133; margin-right: 4px; }
.queue-nums span { font-size: 12px; color: #909399; }
.queue-proc { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
.proc-chip { font-size: 12px; background: #ecf5ff; color: #409eff; padding: 4px 8px; border-radius: 12px; }
.queue-empty { margin-top: 6px; font-size: 12px; color: #909399; }
.video-wrap { display: flex; flex-direction: column; align-items: center; justify-content: center; height: 100%; background: #000; }
.video-el { max-width: 92vw; max-height: 72vh; background: #000; }
.video-ask { color: #fff; font-size: 18px; margin: 16px 0 12px; }
.video-actions { display: flex; gap: 16px; }
.video-hint { margin-bottom: 16px; }
.video-card { padding: 12px; border: 1px solid #e4e7ed; border-radius: 6px; margin-top: 8px; }
.video-card.danger { border-color: #f56c6c; background: #fef0f0; }
.video-title { font-weight: 600; margin-bottom: 4px; display: flex; align-items: center; gap: 4px; }
.video-desc { color: #606266; font-size: 13px; margin-bottom: 4px; }
</style>
