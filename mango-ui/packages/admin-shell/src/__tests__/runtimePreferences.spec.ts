import { beforeEach, describe, expect, it } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { applyShellRuntimeConfigPreferences } from '../runtime/runtimePreferences';
import { useLayoutStore } from '../stores/layout';
import { useThemeStore } from '../stores/theme';

describe('applyShellRuntimeConfigPreferences', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  it('applies theme colors from the shell manifest', () => {
    applyShellRuntimeConfigPreferences({
      theme: { primary: '#096AA7', topBar: '#096AA7', menuBarColor: '#FFFFFF' },
    });

    const theme = useThemeStore();
    expect(theme.primary).toBe('#096AA7');
    expect(theme.topBar).toBe('#096AA7');
    expect(theme.menuBarColor).toBe('#FFFFFF');
  });

  it('applies layout switches from the shell manifest', () => {
    applyShellRuntimeConfigPreferences({
      layout: { layout: 'columns', isTagsview: false, isFixedHeader: true },
    });

    const layout = useLayoutStore();
    expect(layout.layout).toBe('columns');
    expect(layout.isTagsview).toBe(false);
    expect(layout.isFixedHeader).toBe(true);
  });

  it('keeps defaults when the manifest omits theme and layout', () => {
    const theme = useThemeStore();
    const layout = useLayoutStore();
    const primary = theme.primary;
    const layoutType = layout.layout;

    applyShellRuntimeConfigPreferences({});

    expect(theme.primary).toBe(primary);
    expect(layout.layout).toBe(layoutType);
  });
});
