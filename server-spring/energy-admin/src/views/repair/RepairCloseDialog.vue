<template>
  <el-dialog
    :model-value="modelValue"
    @update:model-value="emit('update:modelValue', $event)"
    :title="title"
    width="440px"
  >
    <el-radio-group v-model="type" class="close-opts">
      <el-radio v-for="o in displayOptions" :key="o.value" :value="o.value" border>{{ o.label }}</el-radio>
    </el-radio-group>
    <el-input
      v-model="note"
      type="textarea"
      :rows="3"
      maxlength="200"
      show-word-limit
      placeholder="补充说明（可选）"
      style="margin-top: 12px"
    />
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="loading" @click="submit">提交</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'

const props = defineProps<{
  modelValue: boolean
  title?: string
  options?: { label: string; value: string }[]
  loading?: boolean
}>()
const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'submit', payload: { resolutionType: string; resolution: string }): void
}>()

const defaultOptions = [
  { label: '已完成维修', value: 'DONE' },
  { label: '不在服务范围，已沟通商户自行处理', value: 'OUT_OF_SCOPE' },
  { label: '移交工程维修跟进', value: 'TRANSFER_ENGINEERING' },
]

const displayOptions = computed(() => (props.options && props.options.length ? props.options : defaultOptions))

const type = ref('DONE')
const note = ref('')

watch(() => props.modelValue, (v) => {
  if (v) {
    type.value = 'DONE'
    note.value = ''
  }
})

function submit() {
  emit('submit', { resolutionType: type.value, resolution: note.value.trim() })
}
</script>

<style scoped>
.close-opts { display: flex; flex-direction: column; gap: 10px; width: 100%; }
.close-opts .el-radio { margin-right: 0; }
</style>
