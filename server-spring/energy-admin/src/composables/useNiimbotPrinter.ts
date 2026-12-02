/**
 * 精臣 B1 标签机网页打印 composable
 * 支持 WebUSB (Chrome/Edge 桌面) 和 WebBluetooth (手机/蓝牙版)
 * 依赖 libniimai npm 包
 */
import { ref, reactive, computed } from 'vue'
import {
  createPrinter,
  supportsUsb,
  supportsSerial,
  supportsBluetooth,
  friendlyError,
  fitToPrinthead,
  rotateCanvas,
  type PrinterService,
  type ConnectionKind,
  type PrinterStatus,
} from 'libniimai'

export type PrinterConnection = 'usb' | 'serial' | 'bluetooth' | null

export interface PrintableSpec {
  /** 标签纸原始物理尺寸（用户语义），仅用于 UI 展示 */
  widthMm: number
  heightMm: number
  /** 实际送入打印头时的横向尺寸（≤ B1 打印头 48mm），即画布宽度 */
  printWidthMm?: number
  /** 走纸方向的长度，即画布高度；不传则用 heightMm */
  feedMm?: number
  direction?: 'landscape' | 'portrait'
  labelType?: string
}

/** B1 打印头物理上限：203dpi × 384px ≈ 48mm。横跨方向超过会被裁切。 */
export const B1_PRINTHEAD_MM = 48

/** B1 常用规格预设。
 *  B1 的 printDirection = "top"，画布 width 是横跨打印头的边，height 是走纸方向。
 *  50×30 标签纸：30mm 边横跨打印头（短边贴头），50mm 走纸 → 用户语义上是"横向标签"。
 *  50×70 标签纸：48mm 横跨打印头（取打印头上限），70mm 走纸 → 内容沿走纸方向排。
 */
export const NIIMBOT_B1_PRESETS: Record<string, PrintableSpec> = {
  '50x30': { widthMm: 50, heightMm: 30, printWidthMm: B1_PRINTHEAD_MM, feedMm: 30, direction: 'landscape', labelType: 'NIIMBOT_B1_LABEL_50x30' },
  '50x70': { widthMm: 50, heightMm: 70, printWidthMm: B1_PRINTHEAD_MM, feedMm: 70, direction: 'portrait', labelType: 'NIIMBOT_B1_LABEL_50x70' },
}

const printer = ref<PrinterService | null>(null)
const connection = ref<PrinterConnection>(null)
const connecting = ref(false)
const status = reactive({
  connected: false,
  message: '',
  deviceName: '',
})

function refreshStatus() {
  if (!printer.value) {
    status.connected = false
    status.deviceName = ''
    return
  }
  const s: PrinterStatus = printer.value.getStatus()
  status.connected = s.state !== 'disconnected'
  status.deviceName = s.deviceName || ''
}

/** 检测当前平台是否 iOS Safari —— 这货三个打印机 API 全不支持 */
export function isIOSSafari(): boolean {
  if (typeof navigator === 'undefined') return false
  const nav = navigator as any
  const ua: string = nav.userAgent || ''
  return /iP(hone|od|ad)/.test(ua) && /Safari/.test(ua) && !nav.standalone
}

/** 返回一个人读得懂的"为什么按钮灰了"的原因；支持则返回 null */
export function whyNotSupported(): string | null {
  if (isIOSSafari()) {
    return 'iOS Safari 不支持 Web Serial / WebUSB / Web Bluetooth 任何一种浏览器打印机 API。请换用电脑 Chrome/Edge（USB 或蓝牙均可）、安卓手机 Chrome（蓝牙），或点下方"📱 下载标签图"保存到相册后用精臣官方 App 打印。'
  }
  if (typeof navigator === 'undefined') return '非浏览器环境'
  const nav = navigator as any
  if (!('serial' in nav) && !('usb' in nav) && !('bluetooth' in nav)) {
    const ua = nav.userAgent || ''
    if (/Firefox/.test(ua)) return 'Firefox 不支持浏览器打印机 API，请换用 Chrome 或 Edge。'
    return '当前浏览器不支持 Web Serial / WebUSB / Web Bluetooth。请升级到最新 Chrome 或 Edge，并确保走 HTTPS 或 localhost。'
  }
  return null
}

/** 返回当前浏览器可用的传输方式，优先 serial（NIIMBOT B1 USB 线缆走 Web Serial，避开 claimInterface 错误） */
export function availableKinds(): PrinterConnection[] {
  const arr: PrinterConnection[] = []
  if (typeof navigator === 'undefined') return arr
  const nav = navigator as any
  // NIIMBOT B1 USB 线缆在 Windows 上显示为 CH340 虚拟串口，必须走 Web Serial
  if ('serial' in nav) {
    try { if (supportsSerial()) arr.push('serial') } catch {}
  }
  // WebUSB：需要 Zadig 把 B1 驱动换成 WinUSB，很少人这么做，放最后
  if ('usb' in nav) {
    try { if (supportsUsb()) arr.push('usb') } catch {}
  }
  if ('bluetooth' in nav) {
    try { if (supportsBluetooth()) arr.push('bluetooth') } catch {}
  }
  return arr
}

/** 浏览器是否能调精臣 B1 */
export function canPrintWithNiimbot() {
  return availableKinds().length > 0
}

/** 连接打印机 */
export async function connectPrinter(kind: ConnectionKind): Promise<boolean> {
  if (connecting.value) return false
  connecting.value = true
  status.message = '正在连接打印机...'
  try {
    if (!printer.value) printer.value = createPrinter()
    await printer.value.connect(kind)
    connection.value = kind as PrinterConnection
    refreshStatus()
    status.message = `已连接：${status.deviceName || kind.toUpperCase()}`
    return true
  } catch (err: any) {
    status.connected = false
    status.deviceName = ''
    connection.value = null
    let msg = friendlyError(err) || (err?.message || String(err))
    // 精准识别 claimInterface 错误 → 指导用户改用 Web Serial
    if (msg.includes('claimInterface') || msg.includes('Unable to claim')) {
      msg = 'WebUSB claimInterface 失败。请改用「USB 线缆 · Web Serial」连接（Windows 下精臣 B1 显示为 CH340 串口，Web Serial 原生支持）。'
    } else if (msg.includes('Access denied') || msg.includes('Failed to open serial')) {
      msg = '串口访问被拒。请关闭其他占用 CH340 端口的程序（如精臣官方打印软件）后重试，或换蓝牙连接。'
    }
    status.message = msg
    return false
  } finally {
    connecting.value = false
  }
}

/** 断开连接 */
export async function disconnectPrinter() {
  try {
    if (printer.value) await printer.value.disconnect()
  } catch {}
  refreshStatus()
  if (!status.connected) {
    printer.value = null
    connection.value = null
    status.message = '已断开'
  }
}

/**
 * 把一个绘制好的 canvas 画布送到精臣 B1 打印
 */
export async function printCanvas(canvas: HTMLCanvasElement, spec: PrintableSpec): Promise<boolean> {
  if (!printer.value || !status.connected) {
    status.message = '请先连接打印机'
    return false
  }
  try {
    // 先把"发送打印中..."刷到 UI，再进入同步编码，避免浏览器假死时用户以为按钮没响应
    status.message = '正在准备打印...'
    // 多次让出主线程，确保 loading UI 渲染完成后再进入重型编码
    await new Promise(r => setTimeout(r, 50))
    await new Promise(r => setTimeout(r, 0))
    let src = fitToPrinthead(canvas, printer.value.getStatus().profile!)
    if (spec.direction === 'portrait') {
      // 已在 preset 层把画布按打印头方向排好，这里不再旋转
      src = rotateCanvas(src, 0)
    }
    status.message = '发送中...'
    await new Promise(r => setTimeout(r, 0))
    await printer.value.print(src, { density: 1, copies: 1 })
    status.message = '打印任务已发送 ✓'
    return true
  } catch (err: any) {
    status.message = friendlyError(err) || ('打印失败：' + (err?.message || String(err)))
    return false
  }
}

/** 快捷打印：传入已选 preset 名称 + canvas */
export async function printWithPreset(canvas: HTMLCanvasElement, presetKey: keyof typeof NIIMBOT_B1_PRESETS) {
  const spec = NIIMBOT_B1_PRESETS[presetKey]
  return printCanvas(canvas, spec)
}

export function useNiimbotPrinter() {
  return {
    printer,
    connection,
    connecting,
    status,
    availableKinds: computed(() => availableKinds()),
    canPrintWithNiimbot,
    connectPrinter,
    disconnectPrinter,
    printCanvas,
    printWithPreset,
  }
}
