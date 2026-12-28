/* eslint-disable vue/one-component-per-file -- 单测内联桩组件 */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createApp, defineComponent, h, nextTick, reactive, type App } from 'vue';
import MangoPdfStampLocator from '../MangoPdfStampLocator.vue';
import { fileApi, type FilePreviewLink } from '../../api/file';
import type { MangoPdfStampPosition, MangoPdfStampTemplate } from '../MangoPdfStampLocator.types';

const pdfMock = vi.hoisted(() => {
  const render = vi.fn(() => ({ promise: Promise.resolve(), cancel: vi.fn() }));
  const getViewport = ({ scale }: { scale: number }) => ({
    width: 595 * scale,
    height: 842 * scale,
    scale,
    convertToPdfPoint: (x: number, y: number) => [x / scale, 842 - y / scale],
    convertToViewportPoint: (x: number, y: number) => [x * scale, (842 - y) * scale],
  });
  const getPage = vi.fn(async () => ({ getViewport, render }));
  const doc = { numPages: 2, getPage, destroy: vi.fn() };
  const getDocument = vi.fn(() => ({ promise: Promise.resolve(doc) }));
  return { doc, getDocument, getPage, render };
});

vi.mock('pdfjs-dist', () => ({
  GlobalWorkerOptions: { workerPort: null },
  getDocument: pdfMock.getDocument,
}));
vi.mock('pdfjs-dist/build/pdf.worker.min.mjs?worker&url', () => ({ default: 'mock-pdf-worker.js' }));

class WorkerStub {
  constructor(
    public url: string,
    public options?: unknown,
  ) {}
  terminate() {}
}

const ElButtonStub = defineComponent({
  name: 'ElButton',
  props: { disabled: Boolean },
  setup(props, { slots }) {
    return () => h('button', { disabled: props.disabled, type: 'button' }, slots.default?.());
  },
});

const TEMPLATES: MangoPdfStampTemplate[] = [
  { code: 1, label: '企业公章', icon: '<svg data-seal="1" />', widthMm: 38, heightMm: 38 },
  { code: 2, label: '法人章', icon: '<svg data-seal="2" />', widthMm: 36, heightMm: 36 },
];

const PDF_HEADER = '%PDF-1.7\nmock';

function pdfBlob() {
  return new Blob([PDF_HEADER], { type: 'application/pdf' });
}

function mockPreviewLink(overrides: Partial<FilePreviewLink> = {}) {
  return vi.spyOn(fileApi, 'previewLink').mockResolvedValue({
    fileId: '1001',
    fileName: 'demo.pdf',
    previewUrl: '/api/file-preview/files/preview-entry?token=tk-1',
    renderMode: 'PDF',
    previewToken: 'tk-1',
    expireSeconds: 300,
    ...overrides,
  });
}

function mockPreviewSource() {
  return vi.spyOn(fileApi, 'previewContentByToken').mockResolvedValue({ data: pdfBlob() });
}

async function flushRender() {
  for (let i = 0; i < 20; i += 1) {
    await Promise.resolve();
    await nextTick();
  }
  await new Promise((resolve) => setTimeout(resolve, 0));
  await nextTick();
}

interface LocatorOptions {
  visible?: boolean;
  templates?: MangoPdfStampTemplate[];
  positions?: MangoPdfStampPosition[];
  multi?: boolean;
  fileId?: string;
}

const mountedApps: App[] = [];

async function mountLocator(options: LocatorOptions = {}) {
  const state = reactive({ visible: options.visible ?? true });
  const emitted = {
    confirm: [] as MangoPdfStampPosition[][],
    updateVisible: [] as boolean[],
    cancel: 0,
  };
  const host = document.createElement('div');
  document.body.appendChild(host);
  const app = createApp({
    setup() {
      return () =>
        h(MangoPdfStampLocator, {
          visible: state.visible,
          fileId: options.fileId ?? '1001',
          templates: options.templates ?? TEMPLATES,
          positions: options.positions ?? [],
          multi: options.multi ?? false,
          'onUpdate:visible': (value: boolean) => {
            state.visible = value;
            emitted.updateVisible.push(value);
          },
          onConfirm: (value: MangoPdfStampPosition[]) => emitted.confirm.push(value),
          onCancel: () => {
            emitted.cancel += 1;
          },
        });
    },
  });
  app.component('ElButton', ElButtonStub);
  app.mount(host);
  mountedApps.push(app);
  await flushRender();
  return { host, emitted, state, app };
}

function findButton(host: HTMLElement, text: string): HTMLButtonElement {
  const button = Array.from(host.querySelectorAll('button')).find((item) => item.textContent?.includes(text));
  if (!button) throw new Error(`未找到按钮: ${text}`);
  return button;
}

function dispatchMouseDown(element: Element, options: MouseEventInit = {}) {
  element.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true, ...options }));
}

function dispatchMouseMove(element: Element, options: MouseEventInit = {}) {
  element.dispatchEvent(new MouseEvent('mousemove', { bubbles: true, cancelable: true, ...options }));
}

beforeEach(() => {
  vi.stubGlobal('Worker', WorkerStub);
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);
});

afterEach(() => {
  while (mountedApps.length) mountedApps.pop()?.unmount();
  document.body.innerHTML = '';
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe('MangoPdfStampLocator', () => {
  it('按 templates 渲染工具栏并按 positions 回显签章位置', async () => {
    mockPreviewLink();
    mockPreviewSource();
    const { host } = await mountLocator({
      positions: [{ code: 1, page: 1, x: 50, y: 60 }],
    });
    const thumbs = host.querySelectorAll('.mango-pdf-stamp-thumb');
    expect(thumbs.length).toBe(2);
    expect(Array.from(thumbs).map((item) => item.textContent?.trim())).toEqual(['企业公章', '法人章']);
    const box = host.querySelector('.mango-pdf-stamp__box');
    expect(box).not.toBeNull();
    expect(box?.querySelector('.mango-pdf-stamp__box-meta')?.textContent).toContain('第1页 50,60mm');
  });

  it('选择签章后在页面上点击放下，确定回传页码与毫米坐标', async () => {
    mockPreviewLink();
    mockPreviewSource();
    const { host, emitted } = await mountLocator();
    dispatchMouseDown(host.querySelectorAll('.mango-pdf-stamp-thumb')[0]);
    await nextTick();
    expect(host.querySelector('.mango-pdf-stamp')?.getAttribute('data-mode')).toBe('place');

    const overlay = host.querySelector('.mango-pdf-stamp__overlay');
    if (!overlay) throw new Error('缺少覆盖层');
    dispatchMouseDown(overlay, { clientX: 200, clientY: 300 });
    await nextTick();
    const boxes = host.querySelectorAll('.mango-pdf-stamp__box');
    expect(boxes.length).toBe(1);

    findButton(host, '确定').click();
    await nextTick();
    expect(emitted.confirm).toHaveLength(1);
    expect(emitted.confirm[0]).toHaveLength(1);
    expect(emitted.confirm[0][0]).toMatchObject({ code: 1, page: 1 });
    expect(emitted.confirm[0][0].x).toBeGreaterThan(0);
    expect(emitted.confirm[0][0].y).toBeGreaterThan(0);
    expect(emitted.updateVisible).toContain(false);
  });

  it('单章模式已有位置时不允许再放置第二个签章', async () => {
    mockPreviewLink();
    mockPreviewSource();
    const { host, emitted } = await mountLocator({
      positions: [{ code: 1, page: 1, x: 50, y: 60 }],
    });
    dispatchMouseDown(host.querySelectorAll('.mango-pdf-stamp-thumb')[1]);
    await nextTick();
    const overlay = host.querySelector('.mango-pdf-stamp__overlay');
    if (!overlay) throw new Error('缺少覆盖层');
    dispatchMouseDown(overlay, { clientX: 200, clientY: 300 });
    await nextTick();
    expect(host.querySelectorAll('.mango-pdf-stamp__box')).toHaveLength(1);
    findButton(host, '确定').click();
    await nextTick();
    expect(emitted.confirm[0]).toEqual([{ code: 1, page: 1, x: 50, y: 60 }]);
  });

  it('多章模式下可放置多个签章并分别回传', async () => {
    mockPreviewLink();
    mockPreviewSource();
    const { host, emitted } = await mountLocator({ multi: true });
    const overlay = host.querySelector('.mango-pdf-stamp__overlay');
    if (!overlay) throw new Error('缺少覆盖层');
    dispatchMouseDown(host.querySelectorAll('.mango-pdf-stamp-thumb')[0]);
    await nextTick();
    dispatchMouseDown(overlay, { clientX: 180, clientY: 260 });
    await nextTick();
    dispatchMouseDown(host.querySelectorAll('.mango-pdf-stamp-thumb')[1]);
    await nextTick();
    dispatchMouseDown(overlay, { clientX: 220, clientY: 320 });
    await nextTick();
    expect(host.querySelectorAll('.mango-pdf-stamp__box')).toHaveLength(2);
    findButton(host, '确定').click();
    await nextTick();
    expect(emitted.confirm[0].map((item) => item.code)).toEqual([1, 2]);
    expect(emitted.confirm[0].every((item) => item.page === 1)).toBe(true);
  });

  it('拖动签章时按当前页实际尺寸限制整章不出页面', async () => {
    mockPreviewLink();
    mockPreviewSource();
    const { host, emitted } = await mountLocator({
      positions: [{ code: 1, page: 1, x: 100, y: 150 }],
    });
    const box = host.querySelector('.mango-pdf-stamp__box');
    const overlay = host.querySelector('.mango-pdf-stamp__overlay');
    if (!box || !overlay) throw new Error('缺少签章框或覆盖层');
    dispatchMouseDown(box, { clientX: 0, clientY: 0 });
    await nextTick();
    // 向左上角大幅拖动：页宽 595pt≈210mm、页高 842pt≈297mm，38mm 章半宽半高 19mm
    dispatchMouseMove(overlay, { clientX: -2000, clientY: -2000 });
    await nextTick();
    findButton(host, '确定').click();
    await nextTick();
    const [position] = emitted.confirm[0];
    expect(position.x).toBe(19);
    expect(position.y).toBe(Math.round(842 * (25.4 / 72) - 19));
  });

  it('文件非 PDF 且不可转换时展示明确错误状态', async () => {
    mockPreviewLink({ renderMode: 'IMAGE', previewToken: undefined });
    const { host } = await mountLocator();
    const error = host.querySelector('.mango-pdf-stamp__error');
    expect(error?.textContent).toContain('该文件暂不支持在 PDF 页面上定位');
    expect(host.querySelector('.mango-pdf-stamp__overlay')).toBeNull();
  });

  it('非 PDF 转换中先轮询进度，完成后再读取产物渲染', async () => {
    mockPreviewLink({ renderMode: 'CONVERTING' });
    const progress = vi.spyOn(fileApi, 'previewProgress').mockResolvedValue({ status: 'SUCCEEDED' });
    const artifact = vi.spyOn(fileApi, 'previewArtifact').mockResolvedValue({ data: pdfBlob() });
    const { host } = await mountLocator();
    expect(progress).toHaveBeenCalledWith('tk-1', expect.objectContaining({ signal: expect.any(AbortSignal) }));
    expect(artifact).toHaveBeenCalledWith('tk-1', expect.objectContaining({ signal: expect.any(AbortSignal) }));
    expect(host.querySelector('.mango-pdf-stamp__overlay')).not.toBeNull();
  });

  it('转换失败时展示后端返回的失败原因', async () => {
    mockPreviewLink({ renderMode: 'CONVERTING' });
    vi.spyOn(fileApi, 'previewProgress').mockResolvedValue({ status: 'FAILED', message: '转换服务异常' });
    const { host } = await mountLocator();
    expect(host.querySelector('.mango-pdf-stamp__error')?.textContent).toContain('转换服务异常');
  });

  it('点击取消关闭弹框并触发 cancel 回调', async () => {
    mockPreviewLink();
    mockPreviewSource();
    const { host, emitted } = await mountLocator();
    findButton(host, '取消').click();
    await nextTick();
    expect(emitted.cancel).toBe(1);
    expect(emitted.updateVisible).toContain(false);
    expect(emitted.confirm).toHaveLength(0);
  });
});
