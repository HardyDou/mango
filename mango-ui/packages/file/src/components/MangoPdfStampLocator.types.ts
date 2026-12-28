import type { Component } from 'vue';
import type { FileReference } from '../api/file';

/** 签章类型编码，由宿主定义，位置回传时原样带回。 */
export type MangoPdfStampCode = string | number;

/** 可选签章定义：名称、图标与默认毫米尺寸均由宿主传入。 */
export interface MangoPdfStampTemplate {
  code: MangoPdfStampCode;
  label: string;
  /** 图标支持 SVG 字符串或 Vue 组件。 */
  icon: string | Component;
  /** 默认宽度，单位毫米。 */
  widthMm: number;
  /** 默认高度，单位毫米。 */
  heightMm: number;
}

/** 签章位置：页码从 1 开始，x/y 为 PDF 页面内章中心坐标，单位毫米。 */
export interface MangoPdfStampPosition {
  code: MangoPdfStampCode;
  page: number;
  x: number;
  y: number;
}

export interface MangoPdfStampLocatorProps {
  visible: boolean;
  /** 文件 ID 或 mango-file token；组件按 Mango 文件预览契约读取 PDF。 */
  fileId?: FileReference;
  /** 可选签章定义，工具栏按此列表渲染。 */
  templates?: MangoPdfStampTemplate[];
  /** 回显的已有签章位置，弹框内可继续拖动或删除。 */
  positions?: MangoPdfStampPosition[];
  /** 弹框标题。 */
  title?: string;
  /** 是否允许一次定位多个签章，默认 false。 */
  multi?: boolean;
}
