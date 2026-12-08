import type { FormItemRule } from 'element-plus';
import type { BuiltinValidatorName } from './types';

// 校验器签名与 ElementPlus 规则对象保持一致
type Validator = NonNullable<FormItemRule['validator']>;

// 各格式正则, 语义与 Mango toolsValidate 对齐, creditCode 为补充实现
const patterns = {
  phone: /^1[3-9]\d{9}$/,
  email: /^[\w.%+-]+@[\w-]+(\.[\w-]+)+$/,
  idCard: /(^\d{15}$)|(^\d{17}[\dXx]$)/,
  bankCard: /^\d{12,19}$/,
  chineseName: /^[\u4e00-\u9fa5·]{2,20}$/,
  url: /^(https?|ftp):\/\/[^\s/$.?#].[^\s]*$/i,
  ip: /^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)$/,
  port: /^(0|[1-9]\d{0,3}|[1-5]\d{4}|6[0-4]\d{3}|65[0-4]\d{2}|655[0-2]\d|6553[0-5])$/,
  creditCode: /^[0-9A-HJ-NPQRTUWXY]{2}\d{6}[0-9A-HJ-NPQRTUWXY]{10}$/,
} as const satisfies Record<BuiltinValidatorName, RegExp>;

// 空值不校验, 交给 required 规则处理
function createPatternValidator(pattern: RegExp, message: string): Validator {
  return (_rule, value, callback) => {
    if (value === undefined || value === null || value === '') return callback();
    callback(pattern.test(String(value).trim()) ? undefined : new Error(message));
  };
}

export const builtinValidators: Record<BuiltinValidatorName, Validator> = {
  phone: createPatternValidator(patterns.phone, '请输入正确的手机号'),
  email: createPatternValidator(patterns.email, '请输入正确的邮箱地址'),
  idCard: createPatternValidator(patterns.idCard, '请输入正确的身份证号'),
  bankCard: createPatternValidator(patterns.bankCard, '请输入正确的银行卡号'),
  chineseName: createPatternValidator(patterns.chineseName, '请输入正确的中文姓名'),
  url: createPatternValidator(patterns.url, '请输入正确的 URL 地址'),
  ip: createPatternValidator(patterns.ip, '请输入正确的 IP 地址'),
  port: createPatternValidator(patterns.port, '请输入正确的端口号'),
  creditCode: createPatternValidator(patterns.creditCode, '请输入正确的统一社会信用代码'),
};
