<template>
  <component :is="activeComponent" v-if="activeComponent" />
  <el-empty v-else :description="emptyText" />
</template>

<script setup lang="ts">
import { computed, defineAsyncComponent, inject } from 'vue';
import type { MangoAppRuntime } from '@mango/app-runtime';
import { resolveInformationComponent } from './informationRuntimeMap';
import type { InformationMenu } from './types';

const props = defineProps<{
  menu?: InformationMenu;
  emptyDescription?: string;
}>();

const runtime = inject<MangoAppRuntime | undefined>('mangoRuntime', undefined);

const activeMenu = computed(() => props.menu || (runtime?.menu as InformationMenu | undefined));
const activeComponent = computed(() => {
  const loader = resolveInformationComponent(activeMenu.value?.component);
  return loader
    ? defineAsyncComponent(async () => {
        const module = await loader();
        return (module as { default?: unknown }).default || module;
      })
    : undefined;
});
const emptyText = computed(() => props.emptyDescription || '请选择信息采集菜单');
</script>
