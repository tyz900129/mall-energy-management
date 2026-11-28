<template>
  <div class="repair-stats">
    <el-card shadow="never">
      <template #header>
        <div class="header">
          <span>📊 维修数据仪表盘</span>
          <div class="filters">
            <el-radio-group v-model="period" size="small" @change="load">
              <el-radio-button value="day">日</el-radio-button>
              <el-radio-button value="week">周</el-radio-button>
              <el-radio-button value="month">月</el-radio-button>
            </el-radio-group>
            <el-date-picker v-model="date" type="date" size="small" @change="load" style="width: 140px" />
          </div>
        </div>
      </template>

      <el-row :gutter="16">
        <el-col :span="6"><el-statistic title="总工单" :value="summary.total" /></el-col>
        <el-col :span="6"><el-statistic title="已完成" :value="summary.closed" /></el-col>
        <el-col :span="6"><el-statistic title="处理中" :value="summary.active" /></el-col>
        <el-col :span="6"><el-statistic title="平均时长" :value="summary.avgMin" suffix="min" /></el-col>
      </el-row>
    </el-card>

    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :span="12">
        <el-card shadow="never">
          <template #header>📈 按部门统计</template>
          <div v-for="d in byDept" :key="d.name" class="bar-row">
            <span class="bar-label">{{ d.name }}</span>
            <div class="bar-track">
              <div class="bar-fill" :style="{ width: barWidth(d.count, byDept) }"></div>
            </div>
            <span class="bar-value">{{ d.count }} 单</span>
          </div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <template #header>🏢 楼层热力</template>
          <div v-for="f in byFloor" :key="f.floor" class="bar-row">
            <span class="bar-label">{{ f.floor }}</span>
            <div class="bar-track">
              <div class="bar-fill heat" :style="{ width: barWidth(f.count, byFloor) }"></div>
            </div>
            <span class="bar-value">{{ f.count }} 单</span>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" style="margin-top: 16px">
      <template #header>☁️ 高频报修词云</template>
      <div class="word-cloud">
        <span
          v-for="w in keywordCloud"
          :key="w.keyword"
          class="word"
          :style="{ fontSize: wordSize(w.count) }"
        >{{ w.keyword }}</span>
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { repairApi } from '@/api/repair'

const period = ref<'day' | 'week' | 'month'>('week')
const date = ref(new Date().toISOString().slice(0, 10))

const summary = reactive({ total: 0, closed: 0, active: 0, avgMin: 0 })
const byDept = ref<any[]>([])
const byFloor = ref<any[]>([])
const keywordCloud = ref<any[]>([])

function barWidth(count: number, arr: any[]) {
  const max = Math.max(...arr.map(a => a.count), 1)
  return `${(count / max) * 100}%`
}
function wordSize(count: number) {
  const max = Math.max(...keywordCloud.value.map(w => w.count), 1)
  return `${14 + (count / max) * 24}px`
}

async function load() {
  const params = { period: period.value, date: date.value }
  try {
    const [s, d, f, k] = await Promise.all([
      repairApi.statsSummary(params),
      repairApi.statsByDept(params),
      repairApi.statsByFloor(params),
      repairApi.statsKeywordCloud(params),
    ])
    Object.assign(summary, s)
    byDept.value = d || []
    byFloor.value = f || []
    keywordCloud.value = k || []
  } catch { /* silent */ }
}

onMounted(load)
</script>

<style scoped>
.header { display: flex; justify-content: space-between; align-items: center; }
.filters { display: flex; gap: 8px; }
.bar-row { display: flex; align-items: center; margin-bottom: 8px; gap: 8px; }
.bar-label { width: 80px; font-size: 13px; }
.bar-track { flex: 1; height: 16px; background: #f5f7fa; border-radius: 4px; overflow: hidden; }
.bar-fill { height: 100%; background: #409eff; }
.bar-fill.heat { background: #e6a23c; }
.bar-value { width: 60px; font-size: 13px; }
.word-cloud { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: center; padding: 20px; }
.word { color: #409eff; font-weight: 600; }
</style>
