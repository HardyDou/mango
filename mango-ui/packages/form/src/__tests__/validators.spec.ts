import { describe, expect, it } from 'vitest';
import type { FormItemRule } from 'element-plus';
import { builtinValidators } from '../validators';
import type { BuiltinValidatorName } from '../types';

type Validator = NonNullable<FormItemRule['validator']>;

// 调用校验器并返回错误信息, 用于断言通过/失败
function runValidator(validator: Validator, value: unknown): string | undefined {
  let message: string | undefined;
  (validator as (...args: unknown[]) => void)({}, value, (error?: string | Error) => {
    message = error instanceof Error ? error.message : error;
  });
  return message;
}

describe('builtinValidators', () => {
  it('空值全部放行, 交给 required 规则', () => {
    for (const name of Object.keys(builtinValidators) as BuiltinValidatorName[]) {
      expect(runValidator(builtinValidators[name], undefined)).toBeUndefined();
      expect(runValidator(builtinValidators[name], null)).toBeUndefined();
      expect(runValidator(builtinValidators[name], '')).toBeUndefined();
    }
  });

  it.each<[BuiltinValidatorName, string[]]>([
    ['phone', ['13800138000', '19912345678']],
    ['email', ['a@b.co', 'user.name+tag@example.com']],
    ['idCard', ['110101199003071234', '11010119900307123X', '11010119920229123X']],
    ['bankCard', ['6222021234567890', '1234567890']],
    ['chineseName', ['张三', '欧阳修']],
    ['url', ['https://www.example.com', 'http://example.com/path?x=1']],
    ['ip', ['192.168.0.1', '10.0.0.255']],
    ['creditCode', ['91350100M000100Y43']],
  ])('%s 接受合法值', (name, values) => {
    for (const value of values) {
      expect(runValidator(builtinValidators[name], value)).toBeUndefined();
    }
  });

  it.each<[BuiltinValidatorName, string[]]>([
    ['phone', ['12345678901', '1380013800']],
    ['email', ['a@b.c', 'abc', 'a@.com']],
    // 身份证必须校验出生日期段, 且不能以 0 开头
    [
      'idCard',
      [
        '000000000000000000',
        '110101199013011234',
        '110101199003321234',
        '110101199002301234',
        '110101199002291234',
        '11010119900307123',
      ],
    ],
    ['bankCard', ['0123456789', '123456789', '1234567890123456789012345678901']],
    ['chineseName', ['张', '·张三', '张三··', '张三1']],
    ['url', ['ftp://example.com', 'example.com', 'https://']],
    ['ip', ['256.1.1.1', '1.2.3', '1.2.3.4.5']],
    ['creditCode', ['91350100M000100Y4', '91350100I000100Y43']],
  ])('%s 拒绝非法值', (name, values) => {
    for (const value of values) {
      expect(runValidator(builtinValidators[name], value)).toBeDefined();
    }
  });

  it('port 只接受 1-65535 的整数', () => {
    expect(runValidator(builtinValidators.port, '1')).toBeUndefined();
    expect(runValidator(builtinValidators.port, '65535')).toBeUndefined();
    expect(runValidator(builtinValidators.port, 8080)).toBeUndefined();
    expect(runValidator(builtinValidators.port, '0')).toBeDefined();
    expect(runValidator(builtinValidators.port, '65536')).toBeDefined();
    expect(runValidator(builtinValidators.port, 0)).toBeDefined();
    expect(runValidator(builtinValidators.port, 'abc')).toBeDefined();
    expect(runValidator(builtinValidators.port, '8080abc')).toBeDefined();
    expect(runValidator(builtinValidators.port, '80.5')).toBeDefined();
    expect(runValidator(builtinValidators.port, '8080.9')).toBeDefined();
  });

  it('字符串值先 trim 再校验', () => {
    expect(runValidator(builtinValidators.phone, ' 13800138000 ')).toBeUndefined();
  });
});
