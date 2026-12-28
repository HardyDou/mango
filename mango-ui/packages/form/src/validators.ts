import type { FormItemRule } from 'element-plus';
import type { BuiltinValidatorName } from './types';

// 校验器签名与 ElementPlus 规则对象保持一致
type Validator = NonNullable<FormItemRule['validator']>;

// 各格式规则, 语义与 @mango/common utils/toolsValidate 对齐, creditCode 为补充实现
const patterns = {
  phone: /^1[3-9]\d{9}$/,
  email: /^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/,
  idCard: /^[1-9]\d{5}(18|19|20)\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])\d{3}[\dXx]$/,
  bankCard: /^[1-9]\d{9,29}$/,
  chineseName: /^[\u4e00-\u9fa5]{2,10}$/,
  url: /^https?:\/\/(www\.)?[-a-zA-Z0-9@:%._+~#=]{1,256}\.[a-zA-Z0-9()]{1,6}\b([-a-zA-Z0-9()@:%_+.~#?&/=]*)$/,
  ip: /^(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$/,
  creditCode: /^[0-9A-HJ-NPQRTUWXY]{2}\d{6}[0-9A-HJ-NPQRTUWXY]{10}$/,
} as const satisfies Record<Exclude<BuiltinValidatorName, 'port'>, RegExp>;

// 空值不校验, 交给 required 规则处理
function isEmptyValue(value: unknown): boolean {
  return value === undefined || value === null || value === '';
}

function createPatternValidator(pattern: RegExp, message: string): Validator {
  return (_rule, value, callback) => {
    if (isEmptyValue(value)) return callback();
    callback(pattern.test(String(value).trim()) ? undefined : new Error(message));
  };
}

function isValidIdCard(value: string): boolean {
  if (!patterns.idCard.test(value)) return false;
  const year = Number(value.slice(6, 10));
  const month = Number(value.slice(10, 12));
  const day = Number(value.slice(12, 14));
  const date = new Date(year, month - 1, day);
  return date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day;
}

// 端口与 toolsValidate#verifyPort 一致: 1..65535 的整数
function createPortValidator(message: string): Validator {
  return (_rule, value, callback) => {
    if (isEmptyValue(value)) return callback();
    const raw = String(value).trim();
    const portNum = /^\d+$/.test(raw) ? Number(raw) : Number.NaN;
    callback(Number.isInteger(portNum) && portNum >= 1 && portNum <= 65535 ? undefined : new Error(message));
  };
}

export const builtinValidators: Record<BuiltinValidatorName, Validator> = {
  phone: createPatternValidator(patterns.phone, '请输入正确的手机号'),
  email: createPatternValidator(patterns.email, '请输入正确的邮箱地址'),
  idCard: (_rule, value, callback) => {
    if (isEmptyValue(value)) return callback();
    callback(isValidIdCard(String(value).trim()) ? undefined : new Error('请输入正确的身份证号'));
  },
  bankCard: createPatternValidator(patterns.bankCard, '请输入正确的银行卡号'),
  chineseName: createPatternValidator(patterns.chineseName, '请输入正确的中文姓名'),
  url: createPatternValidator(patterns.url, '请输入正确的 URL 地址'),
  ip: createPatternValidator(patterns.ip, '请输入正确的 IP 地址'),
  port: createPortValidator('请输入正确的端口号'),
  creditCode: createPatternValidator(patterns.creditCode, '请输入正确的统一社会信用代码'),
};
