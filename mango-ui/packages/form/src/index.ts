import './style.css';
import MangoForm from './components/MangoForm/index.vue';
import { normalizeItem, normalizeItems, resolveSubmitArea, typeDefaults } from './normalize';
import type { TypeDefault } from './normalize';
import { builtinValidators } from './validators';
import type {
  BuiltinValidatorName,
  FormItem,
  FormItemType,
  FormItems,
  FormOption,
  FormRuleInput,
  FormSubmitAlign,
  FormSubmitAreaConfig,
  FormSubmitMode,
  GridSpan,
  MangoFormProps,
  NormalizedFormItem,
  NormalizedSection,
  ResolvedSubmitAreaConfig,
} from './types';

export { MangoForm, normalizeItem, normalizeItems, resolveSubmitArea, typeDefaults, builtinValidators };
export type {
  BuiltinValidatorName,
  FormItem,
  FormItemType,
  FormItems,
  FormOption,
  FormRuleInput,
  FormSubmitAlign,
  FormSubmitAreaConfig,
  FormSubmitMode,
  GridSpan,
  MangoFormProps,
  NormalizedFormItem,
  NormalizedSection,
  ResolvedSubmitAreaConfig,
  TypeDefault,
};
