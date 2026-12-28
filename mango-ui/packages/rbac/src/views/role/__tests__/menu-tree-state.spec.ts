import { describe, expect, it } from 'vitest';
import {
  assignedMenuIds,
  MENU_TYPE_BUTTON,
  normalizeMenuIds,
  syncButtonDisabledState,
  toggledMenuIds,
  type MenuTreeNode,
} from '../menu-tree-state';

const buildMenus = (): MenuTreeNode[] => [
  {
    menuId: '1',
    children: [
      {
        menuId: '10',
        children: [
          { menuId: '100' },
          { menuId: '101' },
          { menuId: '200', menuType: MENU_TYPE_BUTTON },
          { menuId: '201', menuType: MENU_TYPE_BUTTON },
        ],
      },
      { menuId: '11' },
    ],
  },
];

describe('role menu tree state', () => {
  it('keeps string ID semantics and removes duplicates', () => {
    expect(normalizeMenuIds([100, '100', '101', '999'])).toEqual(['100', '101', '999']);
  });

  it('checks all descendants when a page is checked', () => {
    expect(toggledMenuIds(buildMenus(), [], '10', true)).toEqual(['1', '10', '100', '101', '200', '201']);
  });

  it('unchecks the button rows of a page when the page is unchecked', () => {
    const checked = ['1', '10', '100', '200', '201', '11'];
    expect(toggledMenuIds(buildMenus(), checked, '10', false)).toEqual(['1', '11']);
  });

  it('checks ancestors along with a button so it never becomes an orphan grant', () => {
    expect(toggledMenuIds(buildMenus(), ['1'], '200', true)).toEqual(['1', '10', '200']);
  });

  it('disables buttons until their page is checked', () => {
    const menus = buildMenus();
    syncButtonDisabledState(menus, ['1']);
    const buttons = menus[0].children![0].children!.filter((node) => node.menuType === MENU_TYPE_BUTTON);
    expect(buttons.map((node) => node.disabled)).toEqual([true, true]);

    syncButtonDisabledState(menus, ['1', '10']);
    expect(buttons.map((node) => node.disabled)).toEqual([false, false]);
  });

  it('submits the stable deduplicated union of checked and half-checked nodes', () => {
    expect(assignedMenuIds(['100', 101], ['10', '1', 101])).toEqual(['100', '101', '10', '1']);
  });
});
