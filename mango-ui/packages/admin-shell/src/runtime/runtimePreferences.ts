import type { MangoRuntimeConfig, MangoRuntimeLayoutConfig, MangoRuntimeTheme } from '@mango/app-runtime';
import { useLayoutStore } from '../stores/layout';
import { useThemeStore } from '../stores/theme';

const THEME_KEYS = [
  'primary',
  'isDark',
  'topBar',
  'topBarColor',
  'menuBar',
  'menuBarColor',
  'menuBarActiveColor',
  'columnsMenuBar',
  'columnsMenuBarColor',
] as const;

/**
 * 把壳清单（runtime-config.json）里的 theme/layout 落到壳的 store。
 * 同一个壳产物因此可以按部署换色换布局，而不必每群各自构建。
 */
export function applyShellRuntimeConfigPreferences(config: Partial<MangoRuntimeConfig>): void {
  applyTheme(config.theme);
  applyLayout(config.layout);
}

function applyTheme(theme?: MangoRuntimeTheme): void {
  if (!theme) return;
  const patch: Record<string, string | boolean> = {};
  for (const key of THEME_KEYS) {
    const value = theme[key];
    if (typeof value === 'string' && value.trim()) {
      patch[key] = value.trim();
    }
  }
  if (Object.keys(patch).length === 0) return;
  useThemeStore().$patch(patch);
  applyThemeCssVariables(patch);
}

/** store 的 setter 会顺手写 CSS 变量；$patch 不会，这里补齐，避免首屏闪一下默认色。 */
function applyThemeCssVariables(patch: Record<string, string | boolean>): void {
  if (typeof document === 'undefined') return;
  const variables: Record<string, string | boolean | undefined> = {
    '--mango-color-primary': patch.primary,
    '--el-color-primary': patch.primary,
    '--mango-bg-top-bar': patch.topBar,
    '--mango-color-top-bar': patch.topBarColor,
    '--mango-bg-menu-bar': patch.menuBar,
    '--mango-color-menu-bar': patch.menuBarColor,
    '--mango-color-menu-active-bg': patch.menuBarActiveColor,
    '--mango-bg-columns-menu-bar': patch.columnsMenuBar,
    '--mango-color-columns-menu-bar': patch.columnsMenuBarColor,
  };
  for (const [name, value] of Object.entries(variables)) {
    if (typeof value === 'string') {
      document.documentElement.style.setProperty(name, value);
    }
  }
}

function applyLayout(layout?: MangoRuntimeLayoutConfig): void {
  if (!layout) return;
  const patch: Record<string, string | boolean> = {};
  for (const [key, value] of Object.entries(layout)) {
    if (typeof value === 'string' && value.trim()) patch[key] = value.trim();
    if (typeof value === 'boolean') patch[key] = value;
  }
  if (Object.keys(patch).length === 0) return;
  useLayoutStore().$patch(patch);
}
