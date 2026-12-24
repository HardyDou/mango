import type { DataScopeMode } from '../../api/role';

export function canConfigureIncludeChildren(mode: DataScopeMode) {
  return mode === 'ORG' || mode === 'SELF_ORG';
}

export function resolveIncludeChildren(mode: DataScopeMode, includeChildren: boolean) {
  if (mode === 'SELF_ORG_AND_CHILDREN') {
    return true;
  }
  return canConfigureIncludeChildren(mode) && includeChildren;
}
