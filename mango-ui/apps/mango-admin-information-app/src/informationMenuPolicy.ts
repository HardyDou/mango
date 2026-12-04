import { normalizeComponentPath } from '@mango/admin-pages';
import { MenuTypeEnum, type InformationMenu } from './types';

/** 只保留本子应用能渲染的菜单分支：可见、非按钮、组件已注册。 */
export function normalizeInformationMenus(source: InformationMenu[], hasComponent: (component?: string) => boolean) {
  return filterVisible(source)
    .map((menu) => pickBranch(menu, hasComponent))
    .filter(Boolean) as InformationMenu[];
}

export function normalizeInformationComponent(component?: string) {
  return normalizeComponentPath(component);
}

function filterVisible(source: InformationMenu[]): InformationMenu[] {
  return source
    .filter((menu) => menu.menuType !== MenuTypeEnum.BUTTON && menu.visible !== 0)
    .map((menu) => ({
      ...menu,
      children: menu.children ? filterVisible(menu.children) : [],
    }));
}

function pickBranch(menu: InformationMenu, hasComponent: (component?: string) => boolean): InformationMenu | undefined {
  const children = (menu.children || [])
    .map((child) => pickBranch(child, hasComponent))
    .filter(Boolean) as InformationMenu[];
  if (!hasComponent(menu.component) && children.length === 0) {
    return undefined;
  }
  return { ...menu, children };
}
