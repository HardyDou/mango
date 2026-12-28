import type { ApiId } from '@mango/api-schema';

/** 按钮菜单类型，对应后端 MenuTypeEnum.BUTTON。 */
export const MENU_TYPE_BUTTON = 3;

export interface MenuTreeNode {
  menuId: ApiId;
  menuType?: number;
  children?: MenuTreeNode[];
  disabled?: boolean;
}

type MenuTreeKey = ApiId | number;

export function normalizeMenuIds(ids: MenuTreeKey[]): string[] {
  return Array.from(new Set(ids.map(String)));
}

function findMenuPath(nodes: MenuTreeNode[], target: string): MenuTreeNode[] | null {
  for (const node of nodes) {
    if (String(node.menuId) === target) {
      return [node];
    }
    const childPath = findMenuPath(node.children || [], target);
    if (childPath) {
      return [node, ...childPath];
    }
  }
  return null;
}

function descendantMenuIds(node: MenuTreeNode): string[] {
  return (node.children || []).flatMap((child) => [String(child.menuId), ...descendantMenuIds(child)]);
}

/**
 * 勾选联动：勾选时带上全部子孙并补齐祖先，取消时一并取消子孙。
 * 权限树使用 check-strictly，父页面与其按钮各自独立授权，联动由这里负责。
 */
export function toggledMenuIds(
  menus: MenuTreeNode[],
  checkedMenuIds: MenuTreeKey[],
  toggledMenuId: MenuTreeKey,
  checked: boolean,
): string[] {
  const checkedIds = new Set(normalizeMenuIds(checkedMenuIds));
  const path = findMenuPath(menus, String(toggledMenuId));
  if (!path) {
    return Array.from(checkedIds);
  }
  const descendants = descendantMenuIds(path[path.length - 1]);
  if (checked) {
    path.forEach((node) => checkedIds.add(String(node.menuId)));
    descendants.forEach((menuId) => checkedIds.add(menuId));
  } else {
    checkedIds.delete(String(toggledMenuId));
    descendants.forEach((menuId) => checkedIds.delete(menuId));
  }
  return Array.from(checkedIds);
}

/** 按钮只能在父页面已勾选时勾选，避免孤儿按钮授权（后端同样拒绝）。 */
export function syncButtonDisabledState(menus: MenuTreeNode[], checkedMenuIds: MenuTreeKey[]): void {
  const checkedIds = new Set(normalizeMenuIds(checkedMenuIds));

  const visit = (nodes: MenuTreeNode[], parentChecked: boolean) => {
    nodes.forEach((node) => {
      if (node.menuType === MENU_TYPE_BUTTON) {
        node.disabled = !parentChecked;
      }
      visit(node.children || [], checkedIds.has(String(node.menuId)));
    });
  };

  visit(menus, true);
}

export function assignedMenuIds(checkedMenuIds: MenuTreeKey[], halfCheckedMenuIds: MenuTreeKey[]): string[] {
  return normalizeMenuIds([...checkedMenuIds, ...halfCheckedMenuIds]);
}
