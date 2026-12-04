import { registerDefaultAdminPages } from '@mango/admin-pages';
import { registerMangoInformationAdminPages } from '@mango/information/admin-pages';

/**
 * 本子应用只注册信息采集页面与基础页面（登录后壳层能力），不注册 cms/file 等其它业务页面。
 */
export function registerInformationAppPages() {
  registerDefaultAdminPages();
  registerMangoInformationAdminPages();
}
