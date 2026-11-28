<template>
  <div class="page">
    <div v-if="!loggedIn" class="card empty-card">
      <p>商户用电安全检查需登录后办理</p>
      <el-button type="primary" @click="login">去登录</el-button>
    </div>

    <template v-else>
      <!-- 月检待检铺位 -->
      <template v-if="mode === 'plan'">
        <div class="card head-card">
          <div class="head-title">商户用电月检</div>
          <div class="head-sub">待检铺位 {{ dueList.length }} 个 · 扫描铺位码可逐台检查</div>
        </div>
        <div v-loading="dueLoading">
          <div v-for="s in dueList" :key="s.stallId" class="card due-card">
            <div class="due-line">
              <b>{{ s.floorName || '' }} {{ s.stallCode }}</b>
              <el-tag size="small" type="warning">待检 {{ s.dueCount }}</el-tag>
            </div>
            <div class="due-sub">{{ s.merchantCode }} {{ s.merchantName }}</div>
            <div class="due-sub">设备 {{ s.deviceCount }} 台 · 最近检查：{{ s.lastCheckAt || '未检查' }}</div>
            <el-button v-if="s.token" type="primary" size="small" @click="goCheck(s.token)">开始检查</el-button>
            <span v-else class="muted">铺位未生成二维码</span>
          </div>
          <div v-if="!dueLoading && dueList.length === 0" class="card empty-card">当前没有待检铺位</div>
        </div>
      </template>

      <!-- 单铺位检查 -->
      <template v-else-if="mode === 'token'">
        <div v-if="loading" class="card empty-card">加载中…</div>
        <template v-else-if="form">
          <div class="card head-card">
            <div class="head-title">{{ form.stallCode }} {{ form.stallName }}</div>
            <div class="head-sub">{{ form.floorName || '' }} {{ form.areaName || '' }}</div>
            <div class="head-row">商户：{{ form.merchantCode }} {{ form.merchantName }}</div>
            <div class="head-row">商户负责人：{{ form.contactName || '未维护' }} {{ form.contactPhone || '' }}</div>
            <div class="head-row">责任商管：{{ form.managerName || '未分配' }} {{ form.managerPhone || '' }}</div>
            <div class="head-row">检查人：{{ form.checkerName || '-' }} · {{ form.checkTime }}</div>
          </div>

          <div v-if="form.devices.length === 0" class="card empty-card">
            当前铺位没有在用设备，请先在设备台账中录入
          </div>

          <div v-for="(d, index) in form.devices" :key="d.id" class="card device-card">
            <div class="device-head">
              <b>{{ index + 1 }}. {{ d.deviceName }}</b>
              <span class="device-tag">{{ d.deviceTypeLabel }} · {{ d.quantity || 1 }} 台</span>
            </div>
            <div class="device-meta">
              功率 {{ d.ratedPowerKw ? d.ratedPowerKw + ' kW' : '未填' }} · {{ d.cycleLabel || '月检' }}
              <span v-if="d.lastCheckAt"> · 上次 {{ d.lastCheckAt }}</span>
            </div>
            <el-radio-group v-model="answers[d.id].result" class="result-group">
              <el-radio-button value="IN_USE">在用</el-radio-button>
              <el-radio-button value="IDLE">闲置</el-radio-button>
              <el-radio-button value="ABNORMAL">异常</el-radio-button>
            </el-radio-group>

            <div v-if="answers[d.id].result === 'ABNORMAL'" class="abnormal-box">
              <el-input
                v-model="answers[d.id].note"
                type="textarea"
                :rows="2"
                maxlength="200"
                show-word-limit
                placeholder="请说明异常情况（必填）"
              />
              <div class="photo-list">
                <div v-for="(p, pi) in answers[d.id].photos" :key="p.url" class="photo-item">
                  <el-image
                    :src="p.preview"
                    :preview-src-list="answers[d.id].photos.map((x: any) => x.preview)"
                    :initial-index="pi"
                    fit="cover"
                    class="photo-img"
                  />
                  <button type="button" class="photo-del" @click="removePhoto(d.id, pi)">×</button>
                </div>
                <label v-if="answers[d.id].photos.length < 3" class="photo-picker" :class="{ disabled: uploadingId === d.id }">
                  <input type="file" accept="image/*" capture="environment" @change="uploadPhoto(d.id, $event)" />
                  <span>{{ uploadingId === d.id ? '上传中' : '拍照' }}</span>
                </label>
              </div>
            </div>
          </div>

          <div v-if="form.devices.length" class="card">
            <el-input v-model="remark" type="textarea" :rows="2" maxlength="200" placeholder="本次检查备注（选填）" />
            <el-button type="primary" class="submit-btn" :loading="submitting" @click="submit">提交检查</el-button>
            <div class="submit-tip">异常设备将自动生成商管整改任务，请如实填写并拍照</div>
          </div>
        </template>
      </template>

      <div v-else class="card empty-card">缺少铺位或计划参数，请重新扫码</div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { compressImage } from '@/utils/image'
import { merchantPowerApi, type DueStall, type PowerCheckForm, type PowerCheckResultValue } from '@/api/merchantPower'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const loggedIn = computed(() => !!userStore.token)
const mode = computed(() => (route.query.token ? 'token' : route.query.planId ? 'plan' : 'none'))
const token = computed(() => String(route.query.token || ''))
const planId = computed(() => (route.query.planId ? Number(route.query.planId) : undefined))

const loading = ref(false)
const form = ref<PowerCheckForm | null>(null)
const remark = ref('')
const submitting = ref(false)
const uploadingId = ref<number | null>(null)
const dueList = ref<DueStall[]>([])
const dueLoading = ref(false)

interface Answer {
  result: PowerCheckResultValue | ''
  note: string
  photos: { url: string; preview: string }[]
}
const answers = reactive<Record<number, Answer>>({})

function login() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function goCheck(stallToken: string) {
  router.replace({ path: '/merchant-power/check', query: { token: stallToken, planId: planId.value || '' } })
  loadForm(stallToken)
}

async function loadForm(stallToken: string = token.value) {
  if (!stallToken) return
  loading.value = true
  try {
    const data = await merchantPowerApi.checkForm(stallToken)
    form.value = data
    Object.keys(answers).forEach(key => delete answers[Number(key)])
    data.devices.forEach(d => {
      answers[d.id] = { result: '', note: '', photos: [] }
    })
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || e?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

async function loadDue() {
  dueLoading.value = true
  try {
    dueList.value = await merchantPowerApi.dueStalls(planId.value)
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || e?.message || '加载失败')
  } finally {
    dueLoading.value = false
  }
}

async function uploadPhoto(deviceId: number, event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) return ElMessage.warning('请选择图片')
  uploadingId.value = deviceId
  try {
    const compressed = await compressImage(file)
    const res = await merchantPowerApi.uploadCheckPhoto(token.value, compressed)
    answers[deviceId].photos.push({ url: res.url, preview: URL.createObjectURL(compressed) })
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || e?.message || '照片上传失败')
  } finally {
    uploadingId.value = null
  }
}

function removePhoto(deviceId: number, index: number) {
  const [photo] = answers[deviceId].photos.splice(index, 1)
  if (photo?.preview) URL.revokeObjectURL(photo.preview)
}

async function submit() {
  if (!form.value) return
  const devices = form.value.devices
  for (const d of devices) {
    const answer = answers[d.id]
    if (!answer.result) {
      return ElMessage.warning(`请选择「${d.deviceName}」的检查结果`)
    }
    if (answer.result === 'ABNORMAL' && !answer.note.trim()) {
      return ElMessage.warning(`请填写「${d.deviceName}」的异常说明`)
    }
  }
  const hasAbnormal = devices.some(d => answers[d.id].result === 'ABNORMAL')
  const hasPhoto = devices.some(d => answers[d.id].photos.length > 0)
  if (hasAbnormal && !hasPhoto) return ElMessage.warning('存在异常设备，请至少上传一张现场照片')

  submitting.value = true
  try {
    const payload = {
      planId: planId.value,
      remark: remark.value,
      items: devices.map(d => ({
        deviceId: d.id,
        result: answers[d.id].result as PowerCheckResultValue,
        note: answers[d.id].note,
        photoUrls: answers[d.id].photos.map(p => p.url)
      }))
    }
    const result = await merchantPowerApi.submitCheck(token.value, payload)
    ElMessage.success(result.result === 'ISSUE' ? `已提交，${result.issueCount} 台异常已推送商管整改` : '检查已提交')
    if (planId.value) {
      router.replace({ path: '/merchant-power/check', query: { planId: planId.value } })
      loadDue()
    } else {
      loadForm()
      remark.value = ''
    }
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || e?.message || '提交失败')
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  if (userStore.token) {
    try { await userStore.restoreSession() } catch { /* 登录态失效按未登录处理 */ }
  }
  if (!loggedIn.value) return
  if (mode.value === 'plan') {
    await loadDue()
  } else if (mode.value === 'token') {
    await loadForm()
  }
})
</script>

<style scoped>
.page { max-width: 640px; margin: 0 auto; padding: 16px; }
.card { background: #fff; border-radius: 12px; padding: 16px; margin-bottom: 12px; box-shadow: 0 1px 3px rgba(0, 0, 0, .08); }
.empty-card { text-align: center; color: #9ca3af; font-size: 14px; }
.head-card { background: linear-gradient(135deg, #eef6ff, #fff); }
.head-title { font-size: 18px; font-weight: 600; color: #111827; }
.head-sub { font-size: 13px; color: #6b7280; margin-top: 4px; }
.head-row { font-size: 13px; color: #4b5563; margin-top: 6px; }
.device-card { padding-bottom: 12px; }
.device-head { display: flex; justify-content: space-between; gap: 8px; font-size: 15px; color: #111827; }
.device-tag { font-size: 12px; color: #2563eb; background: #eff6ff; border-radius: 10px; padding: 2px 8px; white-space: nowrap; }
.device-meta { font-size: 12px; color: #6b7280; margin: 6px 0 10px; }
.result-group { width: 100%; }
.result-group :deep(.el-radio-button) { flex: 1; }
.result-group :deep(.el-radio-button__inner) { width: 100%; }
.abnormal-box { margin-top: 12px; }
.photo-list { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 10px; }
.photo-item, .photo-picker { width: 84px; height: 84px; border-radius: 8px; overflow: hidden; position: relative; }
.photo-img { width: 100%; height: 100%; }
.photo-del { position: absolute; right: 2px; top: 2px; width: 22px; height: 22px; border: 0; border-radius: 50%; background: rgba(0, 0, 0, .55); color: #fff; font-size: 16px; line-height: 1; }
.photo-picker { display: flex; align-items: center; justify-content: center; border: 1px dashed #409eff; background: #f3f8ff; color: #409eff; font-size: 13px; }
.photo-picker input { display: none; }
.photo-picker.disabled { opacity: .6; pointer-events: none; }
.submit-btn { width: 100%; margin-top: 12px; }
.submit-tip { margin-top: 8px; text-align: center; font-size: 12px; color: #9ca3af; }
.due-card { display: flex; flex-direction: column; gap: 6px; }
.due-line { display: flex; justify-content: space-between; align-items: center; font-size: 15px; }
.due-sub { font-size: 13px; color: #6b7280; }
.muted { font-size: 12px; color: #9ca3af; }
@media (max-width: 480px) {
  .page { padding: 12px; }
  .card { padding: 14px; }
}
</style>
