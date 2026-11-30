/**
 * 客户门户（终端应用）登录/注册演示接口。
 *
 * 演示目的：验证「终端应用只允许配置过的账户类型登录」这条平台能力，
 * 因此这里只做最小调用，不做状态管理、不做刷新续期。
 */

// 同源调用：dev/build 由 vite 代理 /api → 后端（见 vite.config.ts 的 createMangoApiProxy）。
const API_BASE = (import.meta.env.VITE_API_BASE as string | undefined) ?? '/api';

/** 终端应用编码：平台里登记的逻辑应用，配置了 CUSTOMER_USER 账户类型。 */
export const CUSTOMER_APP_CODE =
  (import.meta.env.VITE_APP_CODE as string | undefined)?.trim() || 'customer-portal';

/** 演示阶段固定验证码。 */
export const DEMO_CAPTCHA = '123456';

export interface CustomerSession {
  accessToken: string;
  refreshToken: string;
  userId: string;
  nickname?: string;
  actorType?: string;
  partyType?: string;
  tenantId?: string | null;
  memberId?: string | null;
  appCode?: string;
}

interface ApiResponse<T> {
  code: number;
  success: boolean;
  msg: string;
  data: T;
}

export class ApiError extends Error {
  readonly code: number;

  constructor(code: number, message: string) {
    super(message);
    this.code = code;
  }
}

const SESSION_KEY = 'mango.customer.session';

async function post<T>(path: string, body: unknown): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Mango-App-Code': CUSTOMER_APP_CODE },
    body: JSON.stringify(body),
  });
  const payload = (await response.json()) as ApiResponse<T>;
  if (!payload.success) {
    throw new ApiError(payload.code, payload.msg || '请求失败');
  }
  return payload.data;
}

export function registerCustomer(form: { username: string; password: string; nickname?: string; captcha: string }) {
  return post<CustomerSession>('/auth/register', { ...form, appCode: CUSTOMER_APP_CODE });
}

export function loginCustomer(form: { username: string; password: string }) {
  return post<CustomerSession>('/auth/login', { ...form, appCode: CUSTOMER_APP_CODE });
}

export function saveSession(session: CustomerSession) {
  localStorage.setItem(SESSION_KEY, JSON.stringify(session));
}

export function loadSession(): CustomerSession | null {
  const raw = localStorage.getItem(SESSION_KEY);
  if (!raw) {
    return null;
  }
  try {
    return JSON.parse(raw) as CustomerSession;
  } catch {
    localStorage.removeItem(SESSION_KEY);
    return null;
  }
}

export function clearSession() {
  localStorage.removeItem(SESSION_KEY);
}
