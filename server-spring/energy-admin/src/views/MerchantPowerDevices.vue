<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance } from 'element-plus'
import { Download, Plus, Refresh, Search, Upload } from '@element-plus/icons-vue'
import {
  merchantPowerApi,
  type ImportResult,
  type MerchantOption,
  type PowerDevice,
  type PowerDevicePayload,
  type StallOption
} from '@/api/merchantPower'
import { useUserStore } from '@/stores/user'
import { useIsMobile } from '@/composables/useIsMobile'

const userStore = useUserStore()
const isMobile = useIsMobile()

const canManage = computed(() => userStore.hasPermission('merchant.power.manage'))
const canImport = computed(() => userStore.hasPermission('merchant.power.import'))
const canEditContact = computed(
  () =>
    userStore.hasPermission('merchant.power.manage') ||
    userStore.hasPermission('merchant.power.contact.manage')
)

const loading = ref(false)
const rows = ref<PowerDevice[]>([])
const total = ref(0)
const filters = reactive({
  keyword: '',
  deviceType: '',
  status: 'ACTIVE',
  dueSoon: false
})
const page = reactive({ pageNum: 1, pageSize: 20 })

const deviceTypes = [
  { value: 'LIGHTING', label: '照明' },
  { value: 'AC', label: '空调' },
  { value: 'REFRIGERATION', label: '冷藏冷冻' },
  { value: 'COOKING', label: '加工设备' },
  { value: 'DISPLAY', label: '展示设备' },
  { value: 'OTHER', label: '其他' }
]

const cycleOptions = [
  { value: 'MONTHLY', label: '月检（30天）' },
  { value: 'QUARTERLY', label: '季检（90天）' },
  { value: 'HALF_YEARLY', label: '半年检（180天）' },
  { value: 'YEARLY', label: '年检（365天）' },
  { value: 'CUSTOM', label: '自定义天数' }
]

async function load() {
  loading.value = true
  try {
    const res = await merchantPowerApi.page({
      keyword: filters.keyword || undefined,
      deviceType: filters.deviceType || undefined,
      status: filters.status || undefined,
      dueSoon: filters.dueSoon || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize
    })
    rows.value = res?.records ?? []
    total.value = res?.total ?? 0
  } finally {
    loading.value = false
  }
}

function resetFilter() {
  filters.keyword = ''
  filters.deviceType = ''
  filters.status = 'ACTIVE'
  filters.dueSoon = false
  page.pageNum = 1
  load()
}

function search() {
  page.pageNum = 1
  load()
}

function onPageChange(value: number) {
  page.pageNum = value
  load()
}

function onSizeChange(value: number) {
  page.pageSize = value
  page.pageNum = 1
  load()
}

/* ---------- 设备表单 ---------- */
const dialogVisible = ref(false)
const isEdit = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const merchantOptions = ref<MerchantOption[]>([])
const stallOptions = ref<StallOption[]>([])
const merchantLoading = ref(false)

const form = reactive<PowerDevicePayload>({
  merchantId: 0,
  stallId: 0,
  deviceName: '',
  deviceType: 'OTHER',
  brand: '',
  model: '',
  ratedPowerKw: null,
  quantity: 1,
  checkCycle: 'MONTHLY',
  cycleDays: 30,
  lastCheckAt: '',
  remark: ''
})

const rules = {
  merchantId: [{ required: true, message: '请选择商户', trigger: 'change' }],
  stallId: [{ required: true, message: '请选择铺位', trigger: 'change' }],
  deviceName: [{ required: true, message: '请填写设备名称', trigger: 'blur' }]
}

async function searchMerchants(keyword: string) {
  merchantLoading.value = true
  try {
    merchantOptions.value = await merchantPowerApi.merchants(keyword || undefined)
  } finally {
    merchantLoading.value = false
  }
}

async function loadStalls(merchantId: number, selectedStallId?: number) {
  stallOptions.value = merchantId ? await merchantPowerApi.stalls(merchantId) : []
  if (selectedStallId) form.stallId = selectedStallId
}

async function onMerchantChange(value: number) {
  form.stallId = 0
  stallOptions.value = []
  await loadStalls(value)
}

function resetForm() {
  Object.assign(form, {
    merchantId: 0,
    stallId: 0,
    deviceName: '',
    deviceType: 'OTHER',
    brand: '',
    model: '',
    ratedPowerKw: null,
    quantity: 1,
    checkCycle: 'MONTHLY',
    cycleDays: 30,
    lastCheckAt: '',
    remark: ''
  })
  stallOptions.value = []
  editingId.value = null
  formRef.value?.clearValidate()
}

async function openCreate() {
  isEdit.value = false
  resetForm()
  await searchMerchants('')
  dialogVisible.value = true
}

async function openEdit(row: any) {
  isEdit.value = true
  resetForm()
  editingId.value = row.id
  await searchMerchants('')
  if (!merchantOptions.value.some(item => item.id === row.merchantId)) {
    merchantOptions.value.unshift({
      id: row.merchantId,
      merchantCode: row.merchantCode || '',
      merchantName: row.merchantName || '未知商户'
    })
  }
  await loadStalls(row.merchantId, row.stallId)
  Object.assign(form, {
    merchantId: row.merchantId,
    stallId: row.stallId,
    deviceName: row.deviceName,
    deviceType: row.deviceType || 'OTHER',
    brand: row.brand || '',
    model: row.model || '',
    ratedPowerKw: row.ratedPowerKw ?? null,
    quantity: row.quantity ?? 1,
    checkCycle: row.checkCycle || 'MONTHLY',
    cycleDays: row.cycleDays ?? 30,
    lastCheckAt: row.lastCheckAt || '',
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

function onCycleChange(value: string) {
  const map: Record<string, number> = {
    MONTHLY: 30,
    QUARTERLY: 90,
    HALF_YEARLY: 180,
    YEARLY: 365
  }
  if (map[value]) form.cycleDays = map[value]
}

async function submitDevice() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const payload: PowerDevicePayload = {
      ...form,
      brand: form.brand || undefined,
      model: form.model || undefined,
      lastCheckAt: form.lastCheckAt || undefined,
      remark: form.remark || undefined,
      ratedPowerKw: form.ratedPowerKw === null || form.ratedPowerKw === undefined ? null : form.ratedPowerKw
    }
    if (isEdit.value && editingId.value) {
      await merchantPowerApi.update(editingId.value, payload)
      ElMessage.success('设备已更新')
    } else {
      await merchantPowerApi.create(payload)
      ElMessage.success('设备已新增，默认按' + (form.checkCycle === 'MONTHLY' ? '月检' : '所选周期') + '跟踪')
    }
    dialogVisible.value = false
    load()
  } finally {
    submitting.value = false
  }
}

/* ---------- 归档 ---------- */
async function archiveDevice(row: any) {
  try {
    const { value } = await ElMessageBox.prompt(
      `归档后「${row.deviceName}」将从默认列表移除，历史检查记录保留。请填写归档原因：`,
      '归档设备',
      {
        confirmButtonText: '确认归档',
        cancelButtonText: '取消',
        inputPlaceholder: '如：商户撤柜 / 设备报废',
        inputValidator: (input: string) => (input && input.trim() ? true : '请填写归档原因')
      }
    )
    await merchantPowerApi.archive(row.id, value)
    ElMessage.success('设备已归档')
    load()
  } catch {
    // 用户取消
  }
}

/* ---------- 商户联系人 ---------- */
const contactVisible = ref(false)
const contactSaving = ref(false)
const contactForm = reactive({
  merchantId: 0,
  merchantCode: '',
  merchantName: '',
  contactName: '',
  contactPhone: ''
})

function openContact(row: any) {
  contactForm.merchantId = row.merchantId
  contactForm.merchantCode = row.merchantCode || ''
  contactForm.merchantName = row.merchantName || ''
  contactForm.contactName = row.contactName || ''
  contactForm.contactPhone = row.contactPhone || ''
  contactVisible.value = true
}

async function saveContact() {
  contactSaving.value = true
  try {
    await merchantPowerApi.updateContact(contactForm.merchantId, {
      contactName: contactForm.contactName || undefined,
      contactPhone: contactForm.contactPhone || undefined
    })
    ElMessage.success('商户负责人信息已保存')
    contactVisible.value = false
    load()
  } finally {
    contactSaving.value = false
  }
}

/* ---------- 导入导出 ---------- */
const fileInput = ref<HTMLInputElement>()
const importing = ref(false)
const exporting = ref(false)
const importVisible = ref(false)
const importResult = ref<ImportResult | null>(null)

function triggerImport() {
  fileInput.value?.click()
}

async function onFileChange(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  target.value = ''
  if (!file) return
  importing.value = true
  try {
    importResult.value = await merchantPowerApi.importExcel(file)
    importVisible.value = true
    load()
  } finally {
    importing.value = false
  }
}

function saveBlob(data: unknown, fileName: string) {
  const blob = data as Blob
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}

async function exportExcel() {
  exporting.value = true
  try {
    const data = await merchantPowerApi.exportExcel({
      keyword: filters.keyword || undefined,
      deviceType: filters.deviceType || undefined,
      status: filters.status || undefined,
      dueSoon: filters.dueSoon || undefined
    })
    saveBlob(data, `商户用电设备台账_${new Date().toISOString().slice(0, 10)}.xlsx`)
  } finally {
    exporting.value = false
  }
}

async function downloadTemplate() {
  const data = await merchantPowerApi.template()
  saveBlob(data, '商户用电设备导入模板.xlsx')
}

function isDue(row: any) {
  if (!row.nextCheckAt) return false
  const time = new Date(row.nextCheckAt.replace(' ', 'T')).getTime()
  return time - Date.now() <= 7 * 24 * 60 * 60 * 1000
}

function statusTagType(status?: string) {
  return status === 'ARCHIVED' ? 'info' : 'success'
}

onMounted(load)
</script>

<template>
  <div class="merchant-power-page">
    <div class="page-header">
      <div>
        <h2>商户用电设备台账</h2>
        <p class="page-desc">按商铺建立用电设备台账，默认月检；撤柜或换商户自动归档，新商户入驻重新录入。</p>
      </div>
      <div class="header-actions">
        <el-button v-if="canImport" :icon="Download" @click="downloadTemplate">下载模板</el-button>
        <el-button v-if="canImport" :icon="Upload" :loading="importing" @click="triggerImport">导入Excel</el-button>
        <el-button v-if="canImport" :icon="Download" :loading="exporting" @click="exportExcel">导出Excel</el-button>
        <el-button v-if="canManage" type="primary" :icon="Plus" @click="openCreate">新增设备</el-button>
      </div>
    </div>

    <el-card shadow="never" class="filter-card">
      <div class="filter-row">
        <el-input
          v-model="filters.keyword"
          placeholder="设备名称 / 商户 / 铺位"
          clearable
          class="filter-keyword"
          @keyup.enter="search"
        />
        <el-select v-model="filters.deviceType" placeholder="设备类型" clearable class="filter-select">
          <el-option v-for="item in deviceTypes" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="filters.status" placeholder="状态" class="filter-select">
          <el-option label="在用" value="ACTIVE" />
          <el-option label="已归档" value="ARCHIVED" />
          <el-option label="全部" value="ALL" />
        </el-select>
        <el-checkbox v-model="filters.dueSoon">30 天内到期</el-checkbox>
        <el-button type="primary" :icon="Search" @click="search">查询</el-button>
        <el-button :icon="Refresh" @click="resetFilter">重置</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table :data="rows" v-loading="loading" border stripe class="device-table">
        <el-table-column prop="deviceName" label="设备名称" min-width="150" fixed="left">
          <template #default="{ row }">
            <div class="device-name">{{ row.deviceName }}</div>
            <div class="device-sub">{{ row.brand || '' }} {{ row.model || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="deviceTypeLabel" label="类型" width="100" />
        <el-table-column label="商户 / 铺位" min-width="220">
          <template #default="{ row }">
            <div>{{ row.merchantName || '-' }} <span class="muted">({{ row.merchantCode || '-' }})</span></div>
            <div class="muted">{{ row.stallCode || '-' }} {{ row.floorName || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="功率 / 数量" width="130">
          <template #default="{ row }">
            <span v-if="row.ratedPowerKw">{{ row.ratedPowerKw }} kW × {{ row.quantity }}</span>
            <span v-else>-</span>
            <div v-if="row.totalPowerKw" class="muted">合计 {{ row.totalPowerKw }} kW</div>
          </template>
        </el-table-column>
        <el-table-column prop="checkCycleLabel" label="检查周期" width="100" />
        <el-table-column prop="lastCheckAt" label="最近检查" width="170">
          <template #default="{ row }">{{ row.lastCheckAt || '-' }}</template>
        </el-table-column>
        <el-table-column label="下次检查" width="180">
          <template #default="{ row }">
            <span :class="{ 'due-warning': isDue(row) }">{{ row.nextCheckAt || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">
              {{ row.status === 'ARCHIVED' ? '已归档' : '在用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button v-if="canManage && row.status !== 'ARCHIVED'" link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
            <el-button
              v-if="canManage && row.status !== 'ARCHIVED'"
              link
              type="danger"
              @click="archiveDevice(row)"
            >
              归档
            </el-button>
            <el-button v-if="canEditContact" link type="primary" @click="openContact(row)">联系人</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          :current-page="page.pageNum"
          :page-size="page.pageSize"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          background
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </div>
    </el-card>

    <input
      ref="fileInput"
      type="file"
      accept=".xlsx,.xls"
      style="display: none"
      @change="onFileChange"
    />

    <!-- 设备表单 -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑用电设备' : '新增用电设备'"
      :width="isMobile ? '94%' : '680px'"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" class="device-form">
        <el-form-item label="商户" prop="merchantId">
          <el-select
            v-model="form.merchantId"
            filterable
            remote
            :remote-method="searchMerchants"
            :loading="merchantLoading"
            :disabled="isEdit"
            placeholder="搜索商户代码或名称"
            class="full-width"
            @change="onMerchantChange"
          >
            <el-option
              v-for="item in merchantOptions"
              :key="item.id"
              :label="`${item.merchantCode} ${item.merchantName}`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="铺位" prop="stallId">
          <el-select
            v-model="form.stallId"
            :disabled="isEdit || !form.merchantId"
            placeholder="请选择铺位"
            class="full-width"
          >
            <el-option
              v-for="item in stallOptions"
              :key="item.id"
              :label="`${item.stallCode} ${item.stallName}`"
              :value="item.id"
            />
          </el-select>
          <div v-if="form.merchantId && !stallOptions.length" class="form-tip">
            该商户暂无已绑定铺位，请先在铺位管理中维护当前商户。
          </div>
        </el-form-item>
        <el-form-item label="设备名称" prop="deviceName">
          <el-input v-model="form.deviceName" maxlength="128" placeholder="如：双门冷藏柜" />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="设备类型">
            <el-select v-model="form.deviceType" class="full-width">
              <el-option v-for="item in deviceTypes" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="检查周期">
            <el-select v-model="form.checkCycle" class="full-width" @change="onCycleChange">
              <el-option v-for="item in cycleOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="form.checkCycle === 'CUSTOM'" label="周期天数">
            <el-input-number v-model="form.cycleDays" :min="1" :max="3650" controls-position="right" class="full-width" />
          </el-form-item>
          <el-form-item label="品牌">
            <el-input v-model="form.brand" maxlength="64" />
          </el-form-item>
          <el-form-item label="型号">
            <el-input v-model="form.model" maxlength="64" />
          </el-form-item>
          <el-form-item label="额定功率">
            <el-input-number
              v-model="form.ratedPowerKw"
              :min="0"
              :precision="3"
              :step="0.1"
              controls-position="right"
              class="full-width"
            />
            <span class="unit">kW / 台</span>
          </el-form-item>
          <el-form-item label="数量">
            <el-input-number v-model="form.quantity" :min="1" :max="9999" controls-position="right" class="full-width" />
          </el-form-item>
          <el-form-item label="最近检查">
            <el-date-picker
              v-model="form.lastCheckAt"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="不填则从当前时间起算"
              class="full-width"
            />
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitDevice">保存</el-button>
      </template>
    </el-dialog>

    <!-- 商户联系人 -->
    <el-dialog v-model="contactVisible" title="商户负责人" :width="isMobile ? '94%' : '460px'">
      <el-form label-width="88px">
        <el-form-item label="商户">
          <div>{{ contactForm.merchantName }} <span class="muted">({{ contactForm.merchantCode }})</span></div>
        </el-form-item>
        <el-form-item label="负责人">
          <el-input v-model="contactForm.contactName" maxlength="64" placeholder="商户负责人姓名" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="contactForm.contactPhone" maxlength="32" placeholder="商户负责人电话" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="contactVisible = false">取消</el-button>
        <el-button type="primary" :loading="contactSaving" @click="saveContact">保存</el-button>
      </template>
    </el-dialog>

    <!-- 导入结果 -->
    <el-dialog v-model="importVisible" title="导入结果" :width="isMobile ? '94%' : '560px'">
      <el-alert
        v-if="importResult"
        :title="`成功 ${importResult.successCount} 条，失败 ${importResult.failureCount} 条`"
        :type="importResult.failureCount ? 'warning' : 'success'"
        :closable="false"
        show-icon
      />
      <div v-if="importResult?.errors?.length" class="import-errors">
        <div v-for="(error, index) in importResult.errors" :key="index" class="import-error">{{ error }}</div>
      </div>
      <template #footer>
        <el-button type="primary" @click="importVisible = false">知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.merchant-power-page {
  padding: 16px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.page-header h2 {
  margin: 0 0 4px;
  font-size: 20px;
}
.page-desc {
  margin: 0;
  color: #909399;
  font-size: 13px;
}
.header-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.filter-card {
  margin-bottom: 12px;
}
.filter-row {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  align-items: center;
}
.filter-keyword {
  width: 260px;
}
.filter-select {
  width: 150px;
}
.device-name {
  font-weight: 600;
}
.device-sub,
.muted {
  color: #909399;
  font-size: 12px;
}
.due-warning {
  color: #f56c6c;
  font-weight: 600;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.full-width {
  width: 100%;
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 12px;
}
.form-tip {
  color: #e6a23c;
  font-size: 12px;
  line-height: 1.4;
  margin-top: 4px;
}
.unit {
  margin-left: 6px;
  color: #909399;
  font-size: 12px;
}
.import-errors {
  margin-top: 12px;
  max-height: 260px;
  overflow: auto;
}
.import-error {
  color: #f56c6c;
  font-size: 13px;
  line-height: 1.6;
}
@media (max-width: 768px) {
  .merchant-power-page {
    padding: 10px;
  }
  .header-actions {
    width: 100%;
  }
  .header-actions .el-button {
    flex: 1 0 42%;
    margin-left: 0;
  }
  .filter-keyword,
  .filter-select {
    width: 100%;
  }
  .filter-row {
    flex-direction: column;
    align-items: stretch;
  }
  .form-grid {
    grid-template-columns: 1fr;
  }
  .pager {
    justify-content: center;
  }
}
</style>
