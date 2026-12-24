import { describe, expect, it } from 'vitest';
import { canConfigureIncludeChildren, resolveIncludeChildren } from '../data-scope-state';

describe('role data scope includeChildren', () => {
  it('allows includeChildren for ORG and SELF_ORG only', () => {
    expect(canConfigureIncludeChildren('ORG')).toBe(true);
    expect(canConfigureIncludeChildren('SELF_ORG')).toBe(true);
    expect(canConfigureIncludeChildren('SELF_ORG_AND_CHILDREN')).toBe(false);
    expect(canConfigureIncludeChildren('SELF')).toBe(false);
    expect(canConfigureIncludeChildren('ALL')).toBe(false);
  });

  it('submits the configured value for ORG and SELF_ORG', () => {
    expect(resolveIncludeChildren('ORG', true)).toBe(true);
    expect(resolveIncludeChildren('ORG', false)).toBe(false);
    expect(resolveIncludeChildren('SELF_ORG', true)).toBe(true);
    expect(resolveIncludeChildren('SELF_ORG', false)).toBe(false);
  });

  it('forces SELF_ORG_AND_CHILDREN and ignores unrelated modes', () => {
    expect(resolveIncludeChildren('SELF_ORG_AND_CHILDREN', false)).toBe(true);
    expect(resolveIncludeChildren('SELF', true)).toBe(false);
    expect(resolveIncludeChildren('ALL', true)).toBe(false);
  });
});
