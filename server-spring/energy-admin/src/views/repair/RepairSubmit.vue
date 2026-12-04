<template>
  <div class="repair-submit">
    <el-card shadow="never">
      <template #header>
        <div class="title">
          <el-icon><Tools /></el-icon>
          <span>我要报修</span>
        </div>
      </template>

      <!-- 商户扫码带入信息 -->
      <el-alert v-if="merchantContext" type="info" :closable="false" style="margin-bottom: 16px">
        <template #title>
          📍 {{ merchantContext.floorName }} - {{ merchantContext.merchantName }}（{{ merchantContext.merchantType }}）
        </template>
      </el-alert>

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

        <el-form-item label="报修人姓名" required>
          <el-input v-model="form.submitterName" placeholder="您的姓名" />
        </el-form-item>

        <el-form-item label="联系电话" required>
          <el-input v-model="form.submitterPhone" placeholder="方便联系的手机号" />
        </el-form-item>

        <el-form-item v-if="!merchantContext" label="位置（如非铺位）">
          <el-input v-model="form.locationText" placeholder="例如：室外停车场、卸货平台" />
        </el-form-item>

        <el-button type="primary" size="large" style="width: 100%" :loading="submitting" @click="onSubmit">
          提交报修
        </el-button>
      </el-form>
    </el-card>

    <!-- 提交成功 -->
    <el-dialog v-model="successDialog" title="提交成功" width="90%">
      <el-result icon="success" title="报修已提交" :sub-title="`工单编号：${result.ticketNo}`">
        <template #extra>
          <el-alert v-if="result.duplicateOfTicketId" type="warning" :closable="false" style="margin-bottom: 12px">
            该位置近 7 天有未完结工单，我们会优先处理您的新报修。
          </el-alert>
          <p style="color: #909399; font-size: 13px">
            维修人员将在 15 分钟内响应，完结后会通知您评价。
          </p>
        </template>
      </el-result>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed } from 'vue'
import { ElMessageBox, ElMessage } from 'element-plus'
import { Tools, WarningFilled, Plus } from '@element-plus/icons-vue'
import { useRoute } from 'vue-router'
import { repairApi } from '@/api/repair'

const route = useRoute()
const uploadUrl = '/api/v1/upload?fieldCode=repair'

const form = reactive({
  title: '',
  description: '',
  submitterName: '',
  submitterPhone: '',
  locationText: '',
})

const fileList = ref<any[]>([])
const photoUrls = ref<string[]>([])
const matchedVideos = ref<any[]>([])
const isDanger = ref(false)
const dangerWords = ref<string[]>([])
const submitting = ref(false)
const successDialog = ref(false)
const result = ref<any>({})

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
  } catch { /* silent */ }
}

function openVideo(v: any) {
  window.open(v.videoUrl, '_blank')
}

function onUploadSuccess(res: any) {
  photoUrls.value.push(res.url)
}
function onUploadRemove(_f: any, fl: any[]) {
  fileList.value = fl
  photoUrls.value = fl.map((f: any) => f.response?.url).filter(Boolean)
}

async function onSubmit() {
  if (!form.title.trim() || !form.description.trim()) {
    ElMessage.warning('请填写问题简述和描述')
    return
  }
  if (!form.submitterName.trim() || !form.submitterPhone.trim()) {
    ElMessage.warning('请填写报修人姓名和电话')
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
      merchantId: merchantContext.value?.merchantId,
      floorName: merchantContext.value?.floorName,
      stallId: route.query.stallId ? Number(route.query.stallId) : undefined,
      deptId: route.query.deptId ? Number(route.query.deptId) : undefined,
      submitSource: merchantContext.value ? 'MERCHANT_QR' : 'PUBLIC',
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
.title { display: flex; align-items: center; gap: 8px; font-size: 16px; font-weight: 600; }
.video-hint { margin-bottom: 16px; }
.video-card { padding: 12px; border: 1px solid #e4e7ed; border-radius: 6px; margin-top: 8px; }
.video-card.danger { border-color: #f56c6c; background: #fef0f0; }
.video-title { font-weight: 600; margin-bottom: 4px; display: flex; align-items: center; gap: 4px; }
.video-desc { color: #606266; font-size: 13px; margin-bottom: 4px; }
</style>
