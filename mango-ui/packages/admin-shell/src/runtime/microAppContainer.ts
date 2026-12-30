let containerSequence = 0;

/**
 * Wujie 的 `destroy()` 会清空其挂载容器（`el`）。每个页签必须使用独立容器，
 * 否则销毁一个缓存微应用时会把共享容器中当前页签的 DOM 一并清空。
 */
export function createMicroAppTabContainer(root: HTMLElement, tabKey: string): HTMLElement {
  const container = document.createElement('div');
  container.className = 'mango-runtime-tab-container';
  container.dataset.tabKey = tabKey;
  container.dataset.tabContainerId = String(++containerSequence);
  container.style.minHeight = 'inherit';
  root.replaceChildren(container);
  return container;
}
