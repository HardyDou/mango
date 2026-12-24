<template>
  <!-- eslint-disable vue/no-v-html -- 图标来自宿主传入的 templates 配置, 非用户输入 -->
  <MangoDialog
    :model-value="visible"
    :title="title"
    width="min(960px, 94vw)"
    :destroy-on-close="true"
    append-to-body
    class="mango-pdf-stamp-dialog"
    @update:model-value="onDialogVisibleChange"
  >
    <div class="mango-pdf-stamp" :data-mode="interaction">
      <!-- 左栏: 可选签章工具栏, 由宿主传入 templates -->
      <aside class="mango-pdf-stamp__toolbar">
        <div class="mango-pdf-stamp__toolbar-title">选择签章</div>
        <button
          v-for="item in templateViews"
          :key="item.template.code"
          type="button"
          class="mango-pdf-stamp-thumb"
          :class="{ 'is-active': interaction === 'place' && placingCode === item.template.code }"
          :title="item.template.label"
          @mousedown.stop="startPlacing(item.template.code)"
        >
          <div class="mango-pdf-stamp-thumb__icon">
            <span v-if="item.svgIcon" v-html="item.svgIcon" />
            <component :is="item.componentIcon" v-else-if="item.componentIcon" />
          </div>
          <span class="mango-pdf-stamp-thumb__label">{{ item.template.label }}</span>
        </button>
        <div class="mango-pdf-stamp__toolbar-tip">点选上方签章 → 在 PDF 页面点击放下 → 拖动调整位置</div>
      </aside>

      <!-- 中间: PDF 渲染区 -->
      <section class="mango-pdf-stamp__canvas">
        <!-- 滚动容器: 手动放大后页图超出视口时可横向/纵向滚动 -->
        <div class="mango-pdf-stamp__viewport">
          <div v-if="loading" class="mango-pdf-stamp__loading">{{ loadingText }}</div>
          <div v-else-if="error" class="mango-pdf-stamp__error">{{ error }}</div>
          <div
            v-else
            class="mango-pdf-stamp__page-wrap"
            :style="{ width: pageWrapWidth + 'px', height: pageWrapHeight + 'px' }"
          >
            <canvas ref="canvasRef" class="mango-pdf-stamp__canvas-inner" />
            <div
              class="mango-pdf-stamp__overlay"
              @mousedown="onOverlayMouseDown"
              @mousemove="onOverlayMouseMove"
              @mouseup="onOverlayMouseUp"
              @mouseleave="onOverlayMouseUp"
            >
              <!-- 已放下的章: 左上角序号, 右上角删除, 右下角定位信息 -->
              <div
                v-for="view in stampViews"
                :key="view.index"
                class="mango-pdf-stamp__box"
                :class="{ 'is-active': dragState?.index === view.index || activeIndex === view.index }"
                :style="stampBoxStyle(view.position)"
                @mousedown.stop="startStampDrag(view.index, $event)"
              >
                <span v-if="view.svgIcon" class="mango-pdf-stamp__box-icon" v-html="view.svgIcon" />
                <component :is="view.componentIcon" v-else-if="view.componentIcon" class="mango-pdf-stamp__box-icon" />
                <span class="mango-pdf-stamp__box-index">{{ view.index + 1 }}</span>
                <button
                  type="button"
                  class="mango-pdf-stamp__box-remove"
                  title="删除该签章"
                  @mousedown.stop
                  @click.stop="removePosition(view.index)"
                >
                  ×
                </button>
                <span class="mango-pdf-stamp__box-meta">
                  第{{ view.position.page }}页 {{ view.position.x }},{{ view.position.y }}mm
                </span>
              </div>
              <!-- 放置预览（跟随鼠标） -->
              <div
                v-if="interaction === 'place' && placingView"
                class="mango-pdf-stamp__box mango-pdf-stamp__box--ghost"
                :style="{ ...ghostStyle, pointerEvents: 'none' }"
              >
                <span v-if="placingView.svgIcon" class="mango-pdf-stamp__box-icon" v-html="placingView.svgIcon" />
                <component
                  :is="placingView.componentIcon"
                  v-else-if="placingView.componentIcon"
                  class="mango-pdf-stamp__box-icon"
                />
              </div>
            </div>
          </div>
        </div>

        <!-- 翻页/缩放 -->
        <div class="mango-pdf-stamp__controls">
          <el-button size="small" :disabled="pageNum <= 1" @click="gotoPage(pageNum - 1)">上一页</el-button>
          <span class="mango-pdf-stamp__controls-page">{{ pageNum }} / {{ totalPages }}</span>
          <el-button size="small" :disabled="pageNum >= totalPages" @click="gotoPage(pageNum + 1)">下一页</el-button>
          <span class="mango-pdf-stamp__controls-sep" />
          <el-button size="small" @click="zoomStep(-1)">A-</el-button>
          <span class="mango-pdf-stamp__controls-zoom">{{ zoomLabel }}</span>
          <el-button size="small" @click="zoomStep(1)">A+</el-button>
          <el-button size="small" @click="zoomActual">100%</el-button>
          <el-button size="small" @click="fitToWidth">适应宽度</el-button>
        </div>
      </section>
    </div>

    <template #footer>
      <el-button @click="handleCancel">取消</el-button>
      <el-button type="primary" @click="handleConfirm">确定</el-button>
    </template>
  </MangoDialog>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, shallowRef, watch } from 'vue';
import * as pdfjsLib from 'pdfjs-dist';
// 用 Vite worker 地址在运行时创建真实 Web Worker, 避免 pdfjs 的 fake worker 回退在主线程加载 worker 模块
import pdfWorkerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?worker&url';
import { ElMessage } from 'element-plus';
import { MangoDialog } from '@mango/common';
import { useFileApi } from '../composables/useFileApi';
import { normalizeFileId, type FilePreviewLink } from '../api/file';
import type {
  MangoPdfStampCode,
  MangoPdfStampLocatorProps,
  MangoPdfStampPosition,
  MangoPdfStampTemplate,
} from './MangoPdfStampLocator.types';

// pdfjs worker: 复用同一个真实 Worker 实例
let pdfWorkerInstance: Worker | null = null;
function ensureWorker(): void {
  if (!pdfWorkerInstance) {
    pdfWorkerInstance = new Worker(pdfWorkerUrl, { type: 'module' });
    pdfjsLib.GlobalWorkerOptions.workerPort = pdfWorkerInstance;
  }
}

export type { MangoPdfStampCode, MangoPdfStampLocatorProps, MangoPdfStampPosition, MangoPdfStampTemplate };

defineOptions({ name: 'MangoPdfStampLocator' });

const props = withDefaults(defineProps<MangoPdfStampLocatorProps>(), {
  fileId: null,
  templates: () => [],
  positions: () => [],
  title: 'PDF 签章位置设置',
  multi: false,
});
const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'confirm', positions: MangoPdfStampPosition[]): void;
  (e: 'cancel'): void;
}>();

const fileApi = useFileApi();

// ===== 毫米 ↔ PDF 点 ↔ 页面像素 =====
const MM_TO_PT = 72 / 25.4;
const PT_TO_MM = 25.4 / 72;

// ===== PDF 状态 =====
const loading = ref(false);
const error = ref<string>('');
const loadingText = ref('加载 PDF...');
// pdfjs 对象必须用 shallowRef: 普通 ref 会把它包成响应式 Proxy,
// 导致 pdfjs 内部访问私有字段(#pagePromises)时品牌检查失败
const pdfDoc = shallowRef<pdfjsLib.PDFDocumentProxy | null>(null);
const pageNum = ref(1);
const totalPages = ref(0);
// fitWidth=true 时按容器宽度自适应; false 时按 zoom 实际百分比渲染(可超出容器横向滚动)
const fitWidth = ref(true);
const zoom = ref(1);
const zoomLabel = computed(() => (fitWidth.value ? '适应宽度' : `${Math.round(zoom.value * 100)}%`));
// 记录 scale=1 时的页宽, 供"适应宽度"切换手动缩放时换算等效比例
let lastBaseWidth = 595;
// 当前页实际尺寸（毫米），用于边界限制，不再假设固定 A4
let pageSizeMm = { w: 210, h: 297 };
const canvasRef = ref<HTMLCanvasElement | null>(null);
let currentViewport: pdfjsLib.PageViewport | null = null;
let renderTask: { cancel: () => void } | null = null;

// ===== 交互状态 =====
// 'idle' | 'place' | 'drag'
const interaction = ref<'idle' | 'place' | 'drag'>('idle');
const placingCode = ref<MangoPdfStampCode | null>(null);
const ghostDomPos = ref<{ x: number; y: number }>({ x: 0, y: 0 });
const activePositions = ref<MangoPdfStampPosition[]>([]);
const activeIndex = ref<number>(-1);

interface DragState {
  index: number;
  // 鼠标相对印章中心的偏移（覆盖层内部坐标）
  sealOffsetX: number;
  sealOffsetY: number;
}
const dragState = ref<DragState | null>(null);

// ===== 容器尺寸 =====
const pageWrapWidth = ref(520);
const pageWrapHeight = ref(0);

// ===== 签章定义映射 =====
const templateMap = computed(
  () => new Map<MangoPdfStampCode, MangoPdfStampTemplate>(props.templates.map((item) => [item.code, item])),
);
const templateViews = computed(() =>
  props.templates.map((template) => ({
    template,
    svgIcon: typeof template.icon === 'string' ? template.icon : '',
    componentIcon: typeof template.icon === 'string' ? null : template.icon,
  })),
);
const stampViews = computed(() =>
  activePositions.value.map((position, index) => {
    const template = templateMap.value.get(position.code);
    const icon = template?.icon;
    return {
      position,
      index,
      svgIcon: typeof icon === 'string' ? icon : '',
      componentIcon: typeof icon === 'string' ? null : (icon ?? null),
    };
  }),
);
const placingView = computed(() => {
  if (placingCode.value == null) return null;
  const template = templateMap.value.get(placingCode.value);
  if (!template) return null;
  return {
    svgIcon: typeof template.icon === 'string' ? template.icon : '',
    componentIcon: typeof template.icon === 'string' ? null : template.icon,
  };
});

function stampSize(code: MangoPdfStampCode): { w: number; h: number } {
  const template = templateMap.value.get(code);
  return { w: template?.widthMm ?? 30, h: template?.heightMm ?? 30 };
}

// ===== 工具: DOM 像素 ↔ PDF 点 ↔ 毫米 =====
function domCenterToMm(px: number, py: number): { x: number; y: number } {
  if (!currentViewport) return { x: 0, y: 0 };
  // convertToPdfPoint 返回 [ptX, ptY]，PDF 点 → 毫米
  const [ptX, ptY] = currentViewport.convertToPdfPoint(px, py);
  return { x: Math.round(ptX * PT_TO_MM), y: Math.round(ptY * PT_TO_MM) };
}

function mmToDomCenter(xMm: number, yMm: number): { x: number; y: number } {
  if (!currentViewport) return { x: 0, y: 0 };
  const ptX = xMm * MM_TO_PT;
  const ptY = yMm * MM_TO_PT;
  // convertToViewportPoint 返回 [domPx, domPy]
  const [domX, domY] = currentViewport.convertToViewportPoint(ptX, ptY);
  return { x: domX, y: domY };
}

// ===== 预览加载: 基于 Mango 文件预览令牌契约 =====
let loadAbort: AbortController | null = null;
const PREVIEW_POLL_INTERVAL = 1000;
const PREVIEW_POLL_MAX = 600;

// ===== 初始化 =====
watch(
  () => props.visible,
  async (visible) => {
    if (visible) {
      // 深拷贝条目，编辑不影响父组件原数据; 单章模式下只保留一个
      const copied = props.positions.map((p) => ({ ...p }));
      activePositions.value = props.multi ? copied : copied.slice(0, 1);
      activeIndex.value = -1;
      interaction.value = 'idle';
      placingCode.value = null;
      fitWidth.value = true;
      // 每次打开都新建取消句柄, 关闭或重新打开时中断上一轮预览
      loadAbort?.abort();
      const controller = new AbortController();
      loadAbort = controller;
      await loadPdf(controller.signal);
    } else {
      cleanupPreview();
    }
  },
  { immediate: true },
);

// ===== 预览加载: 基于 Mango 文件预览令牌契约 =====
function abortError(): DOMException {
  return new DOMException('aborted', 'AbortError');
}

function sleep(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal.aborted) {
      reject(abortError());
      return;
    }
    const timer = setTimeout(() => {
      signal.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    function onAbort(): void {
      clearTimeout(timer);
      reject(abortError());
    }
    signal.addEventListener('abort', onAbort, { once: true });
  });
}

function withTimeout<T>(promise: Promise<T>, ms: number, message: string): Promise<T> {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(message)), ms);
    promise.then(
      (value) => {
        clearTimeout(timer);
        resolve(value);
      },
      (e) => {
        clearTimeout(timer);
        reject(e);
      },
    );
  });
}

// previewLink 返回的 token 同时用于查询进度和读取产物
function readPreviewToken(link: FilePreviewLink): string {
  if (link.previewToken) return link.previewToken;
  try {
    return new URL(link.previewUrl, window.location.href).searchParams.get('token') ?? '';
  } catch {
    return '';
  }
}

// 等转换完成: 完成立即返回; 失败直接抛出后端原因
async function waitPreviewReady(token: string, signal: AbortSignal): Promise<void> {
  for (let attempt = 0; attempt < PREVIEW_POLL_MAX; attempt += 1) {
    const task = await fileApi.previewProgress(token, { signal });
    if (task.status === 'SUCCEEDED') return;
    if (task.status === 'FAILED' || task.status === 'NOT_SUPPORTED' || task.status === 'CONFIRM_REQUIRED') {
      throw new Error(task.message || '预览生成失败，请下载原文件查看');
    }
    loadingText.value =
      task.status === 'QUEUED' && typeof task.queueAhead === 'number'
        ? `文件转换中，前面还有 ${task.queueAhead} 个任务...`
        : task.message || '文件转换中，请稍候...';
    await sleep(PREVIEW_POLL_INTERVAL, signal);
  }
  throw new Error('预览生成耗时过长，请下载原文件查看');
}

// 产物必须是 PDF 文件头, 避免把错误 JSON 交给 pdfjs 后无声卡住
function isPdfBuffer(buffer: ArrayBuffer): boolean {
  const head = new Uint8Array(buffer, 0, Math.min(5, buffer.byteLength));
  return (
    head.length === 5 &&
    head[0] === 0x25 &&
    head[1] === 0x50 &&
    head[2] === 0x44 &&
    head[3] === 0x46 &&
    head[4] === 0x2d
  );
}

async function readPdfSource(signal: AbortSignal): Promise<ArrayBuffer> {
  const fileId = normalizeFileId(props.fileId);
  if (!fileId) throw new Error('缺少文件 ID');
  const link = await fileApi.previewLink(fileId);
  if (signal.aborted) throw abortError();
  const token = readPreviewToken(link);
  if (link.renderMode === 'PDF') {
    if (!token) throw new Error('预览服务未返回预览令牌，请稍后重试');
    loadingText.value = '正在下载 PDF...';
    const downloaded = await fileApi.previewContentByToken(token, { signal });
    return downloaded.data.arrayBuffer();
  }
  if (link.renderMode === 'CONVERTING') {
    if (!token) throw new Error('预览服务未返回预览令牌，请稍后重试');
    loadingText.value = '文件转换中，请稍候...';
    await waitPreviewReady(token, signal);
    loadingText.value = '正在加载预览文件...';
    const artifact = await fileApi.previewArtifact(token, { signal });
    const buffer = await artifact.data.arrayBuffer();
    if (!isPdfBuffer(buffer)) throw new Error('预览文件格式异常，请下载原文件查看');
    return buffer;
  }
  throw new Error('该文件暂不支持在 PDF 页面上定位');
}

async function loadPdf(signal: AbortSignal) {
  loading.value = true;
  error.value = '';
  loadingText.value = '正在准备预览...';
  try {
    // 确保真实 Web Worker 已创建并注入 pdfjs (workerPort 模式, 无 fake worker 回退)
    ensureWorker();
    const pdfSource = await readPdfSource(signal);
    if (signal.aborted) return;
    const doc = await withTimeout(
      pdfjsLib.getDocument({ data: pdfSource }).promise,
      20000,
      'PDF 渲染超时，请刷新页面重试',
    );
    if (signal.aborted) {
      try {
        doc.destroy();
      } catch {
        /* ok */
      }
      return;
    }
    pdfDoc.value = doc;
    totalPages.value = doc.numPages;
    pageNum.value = 1;
    // 先关闭 loading, 等 canvas DOM 渲染后再渲页面
    loading.value = false;
    await nextTick();
    await renderPage();
  } catch (e) {
    // 弹窗关闭或重新打开导致的取消: 保持静默
    if (signal.aborted) return;
    const msg = e instanceof Error ? e.message : String(e);
    // 业务提示(含中文)直接展示, 其它底层异常补上前缀
    error.value = /[\u4e00-\u9fa5]/.test(msg) ? msg : `PDF 加载失败: ${msg}`;
  } finally {
    if (!signal.aborted) loading.value = false;
  }
}

async function renderPage() {
  if (!pdfDoc.value || !canvasRef.value) return;
  const page = await pdfDoc.value.getPage(pageNum.value);
  const dpr = window.devicePixelRatio || 1;
  const baseViewport = page.getViewport({ scale: 1 });
  lastBaseWidth = baseViewport.width;
  // 记录当前页实际物理尺寸，边界限制按此计算
  pageSizeMm = { w: baseViewport.width * PT_TO_MM, h: baseViewport.height * PT_TO_MM };
  // 适应宽度: 按中间栏可用宽度缩放; 手动缩放: 按百分比渲染, 允许超出容器横向滚动
  const sectionW = canvasRef.value.closest('.mango-pdf-stamp__viewport')?.clientWidth ?? 640;
  const containerW = Math.max(240, sectionW - 4);
  const finalScale = fitWidth.value ? containerW / baseViewport.width : zoom.value;
  const viewport = page.getViewport({ scale: finalScale });
  currentViewport = viewport;
  pageWrapWidth.value = viewport.width;
  pageWrapHeight.value = viewport.height;

  const canvas = canvasRef.value;
  canvas.width = Math.floor(viewport.width * dpr);
  canvas.height = Math.floor(viewport.height * dpr);
  canvas.style.width = viewport.width + 'px';
  canvas.style.height = viewport.height + 'px';

  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  // 页面白底
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, 0, viewport.width, viewport.height);

  // 取消前一次渲染
  if (renderTask) {
    try {
      renderTask.cancel();
    } catch {
      /* ok */
    }
  }
  const task = page.render({ canvasContext: ctx, viewport });
  renderTask = task;
  try {
    await task.promise;
  } catch {
    /* 取消时会抛, 忽略 */
  }
  if (renderTask === task) renderTask = null;
  await nextTick();
}

// ===== 控制: 翻页 / 缩放 =====
async function gotoPage(n: number) {
  if (!pdfDoc.value) return;
  pageNum.value = Math.min(Math.max(1, n), totalPages.value);
  await renderPage();
  activeIndex.value = -1;
}

function zoomStep(delta: number) {
  // 手动缩放: 从当前的等效比例继续加减
  const base = fitWidth.value ? currentViewport && currentViewport.width / lastBaseWidth : zoom.value;
  fitWidth.value = false;
  zoom.value = Math.max(0.2, Math.min(4, +((base || zoom.value) + delta * 0.2).toFixed(2)));
  void renderPage();
}

function zoomActual() {
  fitWidth.value = false;
  zoom.value = 1;
  void renderPage();
}

function fitToWidth() {
  fitWidth.value = true;
  void renderPage();
}

// ===== 工具栏放置模式 =====
function startPlacing(code: MangoPdfStampCode) {
  // 再次点击同一签章: 取消放置模式
  if (interaction.value === 'place' && placingCode.value === code) {
    interaction.value = 'idle';
    placingCode.value = null;
    return;
  }
  // 点击签章后进入放置模式, 在 PDF 页面点击放下
  placingCode.value = code;
  interaction.value = 'place';
}

// ===== 覆盖层事件 =====
function onOverlayMouseDown(e: MouseEvent) {
  if (!currentViewport) return;
  const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
  const domX = e.clientX - rect.left;
  const domY = e.clientY - rect.top;

  if (interaction.value === 'place' && placingCode.value != null) {
    // 单章模式: 只允许定位一个签章
    if (!props.multi && activePositions.value.length >= 1) {
      ElMessage.warning('当前只允许定位一个签章，请先删除已有签章或开启多章模式');
      interaction.value = 'idle';
      placingCode.value = null;
      return;
    }
    const center = domCenterToMm(domX, domY);
    activePositions.value.push({
      code: placingCode.value,
      page: pageNum.value,
      x: center.x,
      y: center.y,
    });
    activeIndex.value = activePositions.value.length - 1;
    interaction.value = 'idle';
    placingCode.value = null;
  } else if (activeIndex.value >= 0) {
    // 点击空白: 取消选中（拖动由 startStampDrag 处理）
    activeIndex.value = -1;
  }
}

function onOverlayMouseMove(e: MouseEvent) {
  if (!currentViewport) return;
  const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
  const domX = e.clientX - rect.left;
  const domY = e.clientY - rect.top;

  if (interaction.value === 'place' && placingCode.value != null) {
    ghostDomPos.value = { x: domX, y: domY };
  }
  if (interaction.value === 'drag' && dragState.value) {
    const st = dragState.value;
    // 印章新中心 = 鼠标 + 偏移（鼠标按下时印章中心已固定的相对位置）
    const centerDomX = domX + st.sealOffsetX;
    const centerDomY = domY + st.sealOffsetY;
    const [ptX, ptY] = currentViewport.convertToPdfPoint(centerDomX, centerDomY);
    const xMm = Math.round(ptX * PT_TO_MM);
    const yMm = Math.round(ptY * PT_TO_MM);
    const idx = st.index;
    const position = activePositions.value[idx];
    if (position) {
      // 边界限制: 整章不能出当前页
      const size = stampSize(position.code);
      const halfW = size.w / 2;
      const halfH = size.h / 2;
      const maxX = Math.round(pageSizeMm.w - halfW);
      const maxY = Math.round(pageSizeMm.h - halfH);
      const minX = Math.round(halfW);
      const minY = Math.round(halfH);
      position.page = pageNum.value;
      position.x = Math.min(maxX, Math.max(minX, xMm));
      position.y = Math.min(maxY, Math.max(minY, yMm));
    }
  }
}

function onOverlayMouseUp() {
  if (interaction.value === 'drag') {
    dragState.value = null;
    interaction.value = 'idle';
  }
}

// ===== 章框拖拽 =====
function startStampDrag(index: number, e: MouseEvent) {
  if (!currentViewport) return;
  const position = activePositions.value[index];
  if (!position) return;
  if (position.page !== pageNum.value) {
    // 不在当前页: 拖一下就把它移动到当前页
    position.page = pageNum.value;
  }
  activeIndex.value = index;
  // 印章中心相对覆盖层的坐标
  const center = mmToDomCenter(position.x, position.y);
  // 鼠标按下时相对覆盖层的坐标
  const overlayRect = (e.currentTarget as HTMLElement).parentElement!.getBoundingClientRect();
  const mouseRelX = e.clientX - overlayRect.left;
  const mouseRelY = e.clientY - overlayRect.top;
  // 印章中心相对鼠标的偏移: 以后移动鼠标时, 中心 = 鼠标 + 偏移
  dragState.value = {
    index,
    sealOffsetX: center.x - mouseRelX,
    sealOffsetY: center.y - mouseRelY,
  };
  interaction.value = 'drag';
  e.preventDefault();
}

// ===== 删除 =====
function removePosition(index: number) {
  activePositions.value.splice(index, 1);
  if (activeIndex.value >= activePositions.value.length) activeIndex.value = activePositions.value.length - 1;
}

// ===== 样式 =====
const ghostStyle = computed(() => {
  if (placingCode.value == null || !currentViewport) return {};
  const sizeMm = stampSize(placingCode.value);
  const sizePx = { w: sizeMm.w * MM_TO_PT * currentViewport.scale, h: sizeMm.h * MM_TO_PT * currentViewport.scale };
  return {
    left: ghostDomPos.value.x - sizePx.w / 2 + 'px',
    top: ghostDomPos.value.y - sizePx.h / 2 + 'px',
    width: sizePx.w + 'px',
    height: sizePx.h + 'px',
    opacity: 0.6,
  } as const;
});

function stampBoxStyle(position: MangoPdfStampPosition): Record<string, string> {
  if (!currentViewport || position.page !== pageNum.value) return { display: 'none' };
  const sizeMm = stampSize(position.code);
  const domCenter = mmToDomCenter(position.x, position.y);
  const w = sizeMm.w * MM_TO_PT * currentViewport.scale;
  const h = sizeMm.h * MM_TO_PT * currentViewport.scale;
  return {
    left: domCenter.x - w / 2 + 'px',
    top: domCenter.y - h / 2 + 'px',
    width: w + 'px',
    height: h + 'px',
  };
}

// ===== 保存 / 取消 =====
function handleConfirm() {
  const bad = activePositions.value.find((p) => !p.page || p.page < 1 || p.page > totalPages.value);
  if (bad) {
    ElMessage.error('存在签章位置页码不合法');
    return;
  }
  const unknown = activePositions.value.find((p) => !templateMap.value.has(p.code));
  if (unknown) {
    ElMessage.error('存在未定义的签章类型');
    return;
  }
  emit(
    'confirm',
    activePositions.value.map((p) => ({ ...p })),
  );
  emit('update:visible', false);
}

function handleCancel() {
  emit('update:visible', false);
  emit('cancel');
}

function onDialogVisibleChange(value: boolean) {
  if (value) return;
  emit('update:visible', false);
  emit('cancel');
}

// ===== 清理 =====
function cleanupPreview() {
  loadAbort?.abort();
  loadAbort = null;
  if (renderTask) {
    try {
      renderTask.cancel();
    } catch {
      /* ok */
    }
  }
  if (pdfDoc.value) {
    try {
      pdfDoc.value.destroy();
    } catch {
      /* ok */
    }
  }
  pdfDoc.value = null;
  totalPages.value = 0;
}

onBeforeUnmount(cleanupPreview);
</script>

<style scoped>
.mango-pdf-stamp {
  display: grid;
  grid-template-columns: 180px minmax(320px, 1fr);
  gap: 12px;

  /* 固定高度: 内容超出时在弹框内部滚动, 不撑破页面 */
  height: 66vh;
  min-height: 420px;
}

/* 窄屏: 收窄工具栏, 把空间让给页图 */
@media (width <= 900px) {
  .mango-pdf-stamp {
    grid-template-columns: 132px minmax(220px, 1fr);
    gap: 8px;
  }
}

/* 工具栏 */
.mango-pdf-stamp__toolbar {
  background: var(--el-fill-color-lighter);
  border-radius: 8px;
  padding: 12px;
}

.mango-pdf-stamp__toolbar-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 10px;
  color: var(--el-text-color-primary);
}

.mango-pdf-stamp__toolbar-tip {
  margin-top: 14px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.6;
}

.mango-pdf-stamp-thumb {
  width: 100%;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  padding: 8px 6px;
  margin-bottom: 8px;
  cursor: grab;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  transition:
    border-color 0.15s,
    box-shadow 0.15s;
}

.mango-pdf-stamp-thumb:hover {
  border-color: var(--el-color-primary-light-5);
}

.mango-pdf-stamp-thumb.is-active {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 2px var(--el-color-primary-light-7);
}

.mango-pdf-stamp-thumb__icon {
  line-height: 0;
}

.mango-pdf-stamp-thumb__icon :deep(svg) {
  width: 64px;
  height: 64px;
}

.mango-pdf-stamp-thumb__label {
  font-size: 12px;
  color: var(--el-text-color-regular);
}

/* PDF 区 */
.mango-pdf-stamp__canvas {
  position: relative;
  background: var(--el-fill-color-light);
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}

/* 页图滚动容器: 放大后可横向/纵向滚动, 控件栏固定在底部 */
.mango-pdf-stamp__viewport {
  flex: 1;
  min-height: 0;
  overflow: auto;
  display: flex;

  /* safe: 页图超出容器时退化为左对齐, 避免居中导致左侧被裁无法滚动 */
  justify-content: safe center;
  align-items: safe center;
  padding: 4px;
}

.mango-pdf-stamp__loading,
.mango-pdf-stamp__error {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.mango-pdf-stamp__error {
  color: var(--el-color-danger);
}

.mango-pdf-stamp__page-wrap {
  position: relative;
  margin: 12px auto 6px;
  box-shadow: 0 2px 10px rgb(0 0 0 / 12%);
  background: var(--el-bg-color);
  line-height: 0;
}

.mango-pdf-stamp__canvas-inner {
  display: block;
}

.mango-pdf-stamp__overlay {
  position: absolute;
  inset: 0;
  cursor: default;
}

.mango-pdf-stamp[data-mode='place'] .mango-pdf-stamp__overlay {
  cursor: crosshair;
}

.mango-pdf-stamp[data-mode='drag'] .mango-pdf-stamp__overlay {
  cursor: grabbing;
}

/* 签章框 */
.mango-pdf-stamp__box {
  position: absolute;
  border: 1px dashed var(--el-color-primary-light-3);
  background: var(--el-color-primary-light-9);
  border-radius: 4px;
  cursor: grab;
  display: flex;
  align-items: center;
  justify-content: center;
  user-select: none;
}

.mango-pdf-stamp__box.is-active {
  border: 1.5px solid var(--el-color-primary);
  box-shadow: 0 0 0 2px var(--el-color-primary-light-7);
}

.mango-pdf-stamp__box--ghost {
  border: 1.5px dashed var(--el-color-primary);
  border-radius: 4px;
}

.mango-pdf-stamp__box-icon {
  line-height: 0;
  pointer-events: none;
}

.mango-pdf-stamp__box-icon :deep(svg) {
  width: 100%;
  height: 100%;
}

/* 左上角: 章序号 */
.mango-pdf-stamp__box-index {
  position: absolute;
  top: -8px;
  left: -8px;
  min-width: 18px;
  height: 18px;
  padding: 0 4px;
  border-radius: 9px;
  background: var(--el-color-primary);
  color: var(--el-color-white);
  font-size: 11px;
  line-height: 18px;
  text-align: center;
  pointer-events: none;
}

/* 右上角: 删除 */
.mango-pdf-stamp__box-remove {
  position: absolute;
  top: -8px;
  right: -8px;
  width: 18px;
  height: 18px;
  padding: 0;
  border: none;
  border-radius: 50%;
  background: var(--el-color-danger);
  color: var(--el-color-white);
  font-size: 13px;
  line-height: 1;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}

.mango-pdf-stamp__box-remove:hover {
  background: var(--el-color-danger-light-3);
}

/* 右下角: 具体定位 */
.mango-pdf-stamp__box-meta {
  position: absolute;
  right: -1px;
  bottom: -17px;
  padding: 0 4px;
  border-radius: 3px;
  background: var(--el-text-color-regular);
  color: var(--el-color-white);
  font-size: 10px;
  line-height: 15px;
  white-space: nowrap;
  pointer-events: none;
}

/* 控件栏 */
.mango-pdf-stamp__controls {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-lighter);
  margin-top: 4px;
}

.mango-pdf-stamp__controls-page {
  font-size: 12px;
  color: var(--el-text-color-regular);
  min-width: 56px;
  text-align: center;
}

.mango-pdf-stamp__controls-zoom {
  font-size: 12px;
  color: var(--el-text-color-regular);
  min-width: 44px;
  text-align: center;
}

.mango-pdf-stamp__controls-sep {
  width: 1px;
  height: 14px;
  background: var(--el-border-color);
  margin: 0 4px;
}
</style>
