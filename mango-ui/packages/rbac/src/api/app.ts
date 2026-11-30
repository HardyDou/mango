import { del, get, post, put } from '@mango/common/utils/request';
import type { ApiId } from '@mango/api-schema';

export interface AppLoginContext {
  contextId?: ApiId;
  appId?: ApiId;
  appCode?: string;
  actorType: string;
  defaultFlag: number;
  status: number;
  sort?: number;
  createTime?: string;
  updateTime?: string;
}

export interface AuthorizationApp {
  appId?: ApiId;
  appCode: string;
  appName: string;
  loginContexts?: AppLoginContext[];
  icon?: string;
  sort?: number;
  status: number;
  remark?: string;
  loginMethods?: string[];
  accessTokenTtl?: number;
  refreshTokenTtl?: number;
  createTime?: string;
  updateTime?: string;
}

export interface AppModuleBinding {
  bindingId?: ApiId;
  appCode: string;
  moduleCode: string;
  moduleName?: string;
  status: number;
  sort?: number;
  createTime?: string;
  updateTime?: string;
}

interface AppLoginContextPayload {
  contextId?: ApiId;
  actorType: string;
  defaultFlag: number;
  status: number;
  sort?: number;
}

interface AuthorizationAppPayload {
  appId?: ApiId;
  appCode: string;
  appName: string;
  loginContexts: AppLoginContextPayload[];
  icon?: string;
  sort?: number;
  status: number;
  remark?: string;
  loginMethods?: string[];
  accessTokenTtl?: number;
  refreshTokenTtl?: number;
}

export const appApi = {
  list: () => get<AuthorizationApp[]>('/authorization/apps'),
  runtime: () => get<AuthorizationApp[]>('/authorization/apps/runtime'),
  runtimeDetail: (appCode: string) =>
    get<AuthorizationApp>('/authorization/apps/runtime/detail', { params: { appCode } }),
  detail: (appId: ApiId) => get<AuthorizationApp>('/authorization/apps/detail', { params: { appId } }),
  create: (data: AuthorizationApp) => post<ApiId>('/authorization/apps', toBackend(data)),
  update: (data: AuthorizationApp) => put<boolean>('/authorization/apps', toBackend(data)),
  delete: (appId: ApiId) => del<boolean>('/authorization/apps', { params: { appId } }),
};

export const appModuleApi = {
  list: (params: { appCode?: string; status?: number } = {}) =>
    get<AppModuleBinding[]>('/authorization/app-modules', { params }),
  save: (data: AppModuleBinding) => post<ApiId>('/authorization/app-modules', data),
  disable: (appCode: string, moduleCode: string) =>
    del<boolean>('/authorization/app-modules', { params: { appCode, moduleCode } }),
  syncMenus: (appCode: string, moduleCode: string) =>
    post<ApiId>('/authorization/app-modules/sync-menus', undefined, { params: { appCode, moduleCode } }),
};

function toBackend(data: AuthorizationApp): AuthorizationAppPayload {
  return {
    appId: data.appId,
    appCode: data.appCode,
    appName: data.appName,
    loginContexts: (data.loginContexts || []).map(toBackendLoginContext),
    icon: data.icon,
    sort: data.sort,
    status: data.status,
    remark: data.remark,
    loginMethods: data.loginMethods,
    accessTokenTtl: data.accessTokenTtl,
    refreshTokenTtl: data.refreshTokenTtl,
  };
}

function toBackendLoginContext(data: AppLoginContext): AppLoginContextPayload {
  return {
    contextId: data.contextId,
    actorType: data.actorType,
    defaultFlag: data.defaultFlag,
    status: data.status,
    sort: data.sort,
  };
}
