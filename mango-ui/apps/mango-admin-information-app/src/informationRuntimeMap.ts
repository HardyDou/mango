import { getPageLoader, normalizeComponentPath } from '@mango/admin-pages';

/** 与后端 `information-common-menu.json` 的模块编码保持一致。 */
export const INFORMATION_MODULE_CODE = 'mango-information';

export function resolveInformationComponent(componentPath?: string) {
  return getPageLoader(INFORMATION_MODULE_CODE, normalizeComponentPath(componentPath));
}
