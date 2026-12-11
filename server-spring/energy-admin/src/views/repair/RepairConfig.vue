<template>
  <div class="repair-config">
    <el-card shadow="never">
      <template #header>
        <div class="header">
          <span>报修配置</span>
          <span class="tip">教学视频规则、危险关键词词典、自定义位置</span>
        </div>
      </template>

      <el-tabs v-model="tab">
        <!-- 视频规则 -->
        <el-tab-pane label="教学视频规则" name="video">
          <div class="toolbar">
            <el-button v-if="canManage" type="primary" @click="openVideo()">新增规则</el-button>
          </div>
          <el-table :data="videos" v-loading="loading" stripe>
            <el-table-column prop="keyword" label="触发关键词" width="140" />
            <el-table-column prop="title" label="视频标题" show-overflow-tooltip />
            <el-table-column prop="category" label="分类" width="80" />
            <el-table-column prop="dangerLevel" label="级别" width="90">
              <template #default="{ row }">
                <el-tag :type="row.dangerLevel === 'DANGER' ? 'danger' : 'info'" size="small">
                  {{ row.dangerLevel === 'DANGER' ? '危险' : '普通' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="sort" label="排序" width="70" />
            <el-table-column label="启用" width="80">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column v-if="canManage" label="操作" width="130" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openVideo(row)">编辑</el-button>
                <el-button link type="danger" size="small" @click="removeVideo(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 关键词 -->
        <el-tab-pane label="关键词词典" name="keyword">
          <div class="toolbar">
            <el-button v-if="canManage" type="primary" @click="openKeyword()">新增关键词</el-button>
          </div>
          <el-table :data="keywords" v-loading="loading" stripe>
            <el-table-column prop="keyword" label="关键词" width="140" />
            <el-table-column prop="category" label="分类" width="80" />
            <el-table-column label="危险词" width="90">
              <template #default="{ row }">
                <el-tag v-if="row.dangerFlag" type="danger" size="small">危险</el-tag>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column prop="hitCount" label="命中次数" width="100" />
            <el-table-column v-if="canManage" label="操作" width="130" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openKeyword(row)">编辑</el-button>
                <el-button link type="danger" size="small" @click="removeKeyword(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 自定义位置 -->
        <el-tab-pane label="自定义位置" name="location">
          <div class="toolbar">
            <el-button v-if="canManage" type="primary" @click="openLocation()">新增位置</el-button>
          </div>
          <el-table :data="locations" v-loading="loading" stripe>
            <el-table-column prop="floorName" label="楼层" width="120" />
            <el-table-column prop="name" label="位置名称" show-overflow-tooltip />
            <el-table-column prop="sort" label="排序" width="80" />
            <el-table-column label="启用" width="80">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column v-if="canManage" label="操作" width="130" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openLocation(row)">编辑</el-button>
                <el-button link type="danger" size="small" @click="removeLocation(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 公共区域码 -->
        <el-tab-pane label="公共区域码" name="qr">
          <el-alert type="info" :closable="false" style="margin-bottom: 12px">
            <template #title>
              铺位报修无需单独发码：现有铺位码（/operation/stall/xxx）落地页已内置「我要报修」入口。
              这里只生成按楼层的公共区域码，供保洁、保安、顾客在公共区域扫码报修。
            </template>
          </el-alert>
          <el-row :gutter="12" class="toolbar">
            <el-col :span="8">
              <el-button @click="openBatchExport">去导出铺位二维码</el-button>
              <el-button @click="openEntry">打开通用入口页</el-button>
              <el-button type="primary" :loading="qrLoading" @click="loadQrOptions">刷新楼层</el-button>
            </el-col>
          </el-row>
          <el-table :data="floors" v-loading="qrLoading" stripe>
            <el-table-column prop="floor" label="楼层" width="160" />
            <el-table-column label="扫码入口地址" show-overflow-tooltip>
              <template #default="{ row }">{{ origin }}/repair/submit?floor={{ row.floor }}</template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="downloadFloorQr(row.floor)">下载二维码</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="!qrLoading && floors.length === 0" class="empty-tip">暂无楼层数据，请先在铺位管理中维护楼层</div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 视频规则弹窗 -->
    <el-dialog v-model="videoDialog" :title="videoForm.id ? '编辑视频规则' : '新增视频规则'" width="560px">
      <el-form :model="videoForm" label-width="100px">
        <el-form-item label="触发关键词" required>
          <el-input v-model="videoForm.keyword" placeholder="问题描述命中该词时推荐此视频" />
        </el-form-item>
        <el-form-item label="视频标题" required><el-input v-model="videoForm.title" /></el-form-item>
        <el-form-item label="上传视频">
          <el-upload :show-file-list="false" :http-request="uploadVideoFile" accept="video/mp4,video/webm,video/quicktime">
            <el-button :loading="videoUploading">{{ videoUploading ? '上传中 ' + uploadPercent + '%' : '选择视频并上传' }}</el-button>
          </el-upload>
          <span v-if="videoForm.videoUrl" class="uploaded-tip">{{ videoForm.videoUrl }}</span>
        </el-form-item>
        <el-form-item label="视频来源" required>
          <el-select
            v-model="videoForm.videoUrl"
            filterable
            placeholder="从已上传视频中选择"
            style="width: 100%"
          >
            <el-option
              v-for="v in uploadedVideos"
              :key="v.id"
              :value="v.url"
              :label="`${v.fileName} · ${fmtSize(v.fileSize)} · ${v.uploadedAt}`"
            />
          </el-select>
          <div v-if="videoForm.videoUrl && !isUploadedUrl(videoForm.videoUrl)" class="uploaded-tip warn">
            当前地址不在已上传列表中：{{ videoForm.videoUrl }}（历史路径，请重新选择）
          </div>
        </el-form-item>
        <el-form-item label="封面地址"><el-input v-model="videoForm.thumbnailUrl" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="videoForm.category" style="width:160px">
            <el-option value="ELE" label="电气" /><el-option value="WAT" label="水暖" />
            <el-option value="AIR" label="空调" /><el-option value="OTH" label="其他" />
          </el-select>
        </el-form-item>
        <el-form-item label="级别">
          <el-radio-group v-model="videoForm.dangerLevel">
            <el-radio value="NORMAL">普通</el-radio>
            <el-radio value="DANGER">危险</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序"><el-input-number v-model="videoForm.sort" :min="0" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="videoForm.enabled" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="videoForm.description" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="videoDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveVideo">保存</el-button>
      </template>
    </el-dialog>

    <!-- 关键词弹窗 -->
    <el-dialog v-model="keywordDialog" :title="keywordForm.id ? '编辑关键词' : '新增关键词'" width="480px">
      <el-form :model="keywordForm" label-width="90px">
        <el-form-item label="关键词" required><el-input v-model="keywordForm.keyword" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="keywordForm.category" style="width:160px">
            <el-option value="ELE" label="电气" /><el-option value="WAT" label="水暖" />
            <el-option value="AIR" label="空调" /><el-option value="OTH" label="其他" />
          </el-select>
        </el-form-item>
        <el-form-item label="危险词"><el-switch v-model="keywordForm.dangerFlag" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="keywordForm.status" style="width:160px">
            <el-option value="ACTIVE" label="生效" /><el-option value="PENDING" label="待审" />
            <el-option value="REJECTED" label="停用" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="keywordDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveKeyword">保存</el-button>
      </template>
    </el-dialog>

    <!-- 位置弹窗 -->
    <el-dialog v-model="locationDialog" :title="locationForm.id ? '编辑位置' : '新增位置'" width="480px">
      <el-form :model="locationForm" label-width="90px">
        <el-form-item label="位置名称" required><el-input v-model="locationForm.name" placeholder="如：室外停车场、屋顶、卸货平台" /></el-form-item>
        <el-form-item label="楼层"><el-input v-model="locationForm.floorName" placeholder="可空，如 B1" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="locationForm.sort" :min="0" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="locationForm.enabled" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="locationDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveLocation">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRouter } from 'vue-router'
import { repairApi } from '@/api/repair'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const canManage = computed(() => userStore.hasPermission('repair.config.manage'))

const tab = ref<'video' | 'keyword' | 'location'>('video')
const loading = ref(false)
const saving = ref(false)
const videos = ref<any[]>([])
const keywords = ref<any[]>([])
const locations = ref<any[]>([])

const videoDialog = ref(false)
const videoUploading = ref(false)
const uploadPercent = ref(0)
const uploadedVideos = ref<any[]>([])

function fmtSize(n?: number) {
  if (!n) return '-'
  return (n / 1024 / 1024).toFixed(1) + ' MB'
}
function isUploadedUrl(url: string) {
  return uploadedVideos.value.some((v) => v.url === url)
}
async function loadUploadedVideos() {
  try {
    uploadedVideos.value = (await repairApi.configVideos()) || []
  } catch {
    uploadedVideos.value = []
  }
}

async function uploadVideoFile(opt: any) {
  if (opt.file && opt.file.size > 200 * 1024 * 1024) {
    ElMessage.warning('视频不能超过 200MB')
    return
  }
  const fd = new FormData()
  fd.append('file', opt.file)
  videoUploading.value = true
  uploadPercent.value = 0
  try {
    const res = await repairApi.uploadVideo(fd, (p) => { uploadPercent.value = p })
    await loadUploadedVideos()
    videoForm.videoUrl = res.url
    ElMessage.success('视频已上传，已自动选中')
  } catch (e: any) {
    ElMessage.error(e?.message || '视频上传失败')
  } finally {
    videoUploading.value = false
  }
}
const keywordDialog = ref(false)
const locationDialog = ref(false)

const videoForm = reactive<any>({})
const keywordForm = reactive<any>({})
const locationForm = reactive<any>({})

async function loadAll() {
  loading.value = true
  try {
    const [v, k, l] = await Promise.all([
      repairApi.configVideoRules(),
      repairApi.configKeywords(),
      repairApi.configLocations(),
    ])
    videos.value = v || []
    keywords.value = k || []
    locations.value = l || []
  } finally {
    loading.value = false
  }
}

function clear(obj: any) { Object.keys(obj).forEach(k => delete obj[k]) }

function openVideo(row?: any) {
  clear(videoForm)
  Object.assign(videoForm, row
    ? { ...row }
    : { category: 'OTH', dangerLevel: 'NORMAL', sort: 0, enabled: 1 })
  videoDialog.value = true
  loadUploadedVideos()
}
async function saveVideo() {
  saving.value = true
  try {
    const { id, ...data } = videoForm
    if (id) await repairApi.updateVideoRule(id, data)
    else await repairApi.createVideoRule(data)
    ElMessage.success('已保存')
    videoDialog.value = false
    await loadAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally { saving.value = false }
}
async function removeVideo(row: any) {
  await ElMessageBox.confirm(`确定删除规则「${row.keyword}」？`, '删除确认', { type: 'warning' })
  await repairApi.deleteVideoRule(row.id)
  ElMessage.success('已删除')
  await loadAll()
}

function openKeyword(row?: any) {
  clear(keywordForm)
  Object.assign(keywordForm, row
    ? { ...row }
    : { category: 'OTH', dangerFlag: 0, status: 'ACTIVE' })
  keywordDialog.value = true
}
async function saveKeyword() {
  saving.value = true
  try {
    const { id, ...data } = keywordForm
    if (id) await repairApi.updateKeyword(id, data)
    else await repairApi.createKeyword(data)
    ElMessage.success('已保存')
    keywordDialog.value = false
    await loadAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally { saving.value = false }
}
async function removeKeyword(row: any) {
  await ElMessageBox.confirm(`确定删除关键词「${row.keyword}」？`, '删除确认', { type: 'warning' })
  await repairApi.deleteKeyword(row.id)
  ElMessage.success('已删除')
  await loadAll()
}

function openLocation(row?: any) {
  clear(locationForm)
  Object.assign(locationForm, row ? { ...row } : { sort: 0, enabled: 1 })
  locationDialog.value = true
}
async function saveLocation() {
  saving.value = true
  try {
    const { id, ...data } = locationForm
    if (id) await repairApi.updateLocation(id, data)
    else await repairApi.createLocation(data)
    ElMessage.success('已保存')
    locationDialog.value = false
    await loadAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally { saving.value = false }
}
async function removeLocation(row: any) {
  await ElMessageBox.confirm(`确定删除位置「${row.name}」？`, '删除确认', { type: 'warning' })
  await repairApi.deleteLocation(row.id)
  ElMessage.success('已删除')
  await loadAll()
}

// ============ 公共区域码（按楼层） ============
const router = useRouter()
const origin = window.location.origin
const floors = ref<Array<{ floor: string }>>([])
const qrLoading = ref(false)

async function loadQrOptions() {
  qrLoading.value = true
  try {
    const data = await repairApi.entryOptions()
    floors.value = (data?.floors || []).map((f: string) => ({ floor: f }))
  } catch (e: any) {
    ElMessage.error(e?.message || '楼层加载失败')
  } finally {
    qrLoading.value = false
  }
}

async function downloadFloorQr(floor: string) {
  try {
    const blob = await repairApi.floorQr(floor)
    const url = URL.createObjectURL(blob as Blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `报修入口_${floor}.png`
    a.click()
    URL.revokeObjectURL(url)
  } catch (e: any) {
    ElMessage.error(e?.message || '二维码生成失败')
  }
}

function openBatchExport() { router.push('/qr-batch-export') }
function openEntry() { window.open('/repair/submit', '_blank') }

onMounted(() => { loadAll(); loadQrOptions() })
</script>

<style scoped>
.header { display: flex; justify-content: space-between; align-items: baseline; }
.header .tip { color: #909399; font-size: 12px; }
.toolbar { margin-bottom: 12px; }
.empty-tip { color: #909399; font-size: 13px; margin-top: 8px; }
.uploaded-tip { margin-left: 10px; font-size: 12px; color: #67c23a; }
.uploaded-tip.warn { margin-left: 0; color: #e6a23c; }
</style>
