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

        <!-- 报修入口二维码 -->
        <el-tab-pane label="入口二维码" name="qr">
          <el-row :gutter="12" class="toolbar">
            <el-col :span="5"><el-input v-model="qrStallId" placeholder="铺位 ID（可空）" clearable /></el-col>
            <el-col :span="5"><el-input v-model="qrDeptId" placeholder="部门 ID（可空）" clearable /></el-col>
            <el-col :span="8">
              <el-button type="primary" :loading="qrLoading" @click="genQr">生成预览</el-button>
              <el-button :disabled="!qrUrl" @click="downloadQr">下载 PNG</el-button>
            </el-col>
          </el-row>
          <div class="qr-preview">
            <img v-if="qrUrl" :src="qrUrl" alt="报修入口二维码" />
            <span v-else class="empty-tip">输入铺位/部门后生成，扫码直达 /repair/submit</span>
          </div>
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
        <el-form-item label="视频地址" required><el-input v-model="videoForm.videoUrl" placeholder="/videos/xxx.mp4 或完整 URL" /></el-form-item>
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
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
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

// ============ 入口二维码 ============
const qrStallId = ref('')
const qrDeptId = ref('')
const qrUrl = ref('')
const qrLoading = ref(false)

async function genQr() {
  qrLoading.value = true
  try {
    if (qrUrl.value) { URL.revokeObjectURL(qrUrl.value); qrUrl.value = '' }
    const params: any = {}
    if (qrStallId.value) params.stallId = Number(qrStallId.value)
    if (qrDeptId.value) params.deptId = Number(qrDeptId.value)
    const blob = await repairApi.entryQr(params)
    qrUrl.value = URL.createObjectURL(blob as Blob)
  } catch (e: any) {
    ElMessage.error(e?.message || '生成失败')
  } finally {
    qrLoading.value = false
  }
}

function downloadQr() {
  if (!qrUrl.value) return
  const a = document.createElement('a')
  a.href = qrUrl.value
  a.download = `报修入口_${qrStallId.value || 'all'}_${qrDeptId.value || 'all'}.png`
  a.click()
}

onMounted(loadAll)
onBeforeUnmount(() => { if (qrUrl.value) URL.revokeObjectURL(qrUrl.value) })
</script>

<style scoped>
.header { display: flex; justify-content: space-between; align-items: baseline; }
.header .tip { color: #909399; font-size: 12px; }
.toolbar { margin-bottom: 12px; }
.qr-preview { display: flex; align-items: center; justify-content: center; min-height: 320px; }
.qr-preview img { width: 320px; height: 320px; border: 1px solid #ebeef5; }
.empty-tip { color: #909399; font-size: 13px; }
</style>
