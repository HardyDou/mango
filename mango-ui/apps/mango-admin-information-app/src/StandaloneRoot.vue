<template>
  <router-view v-if="route.path === '/login'" />
  <main v-else v-loading="loading" class="information-page-only">
    <InformationRuntimeRoot :menu="activeMenu" :empty-description="emptyDescription" />
  </main>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { get, Session } from '@mango/common';
import InformationRuntimeRoot from './InformationRuntimeRoot.vue';
import { resolveInformationComponent } from './informationRuntimeMap';
import { normalizeInformationMenus } from './informationMenuPolicy';
import type { InformationMenu } from './types';

/** 登录后回跳的地址键，与 `mango-admin` 的 standalone 约定一致。 */
const LOGIN_REDIRECT_KEY = 'MANGO_INFORMATION_LOGIN_REDIRECT';

const route = useRoute();
const router = useRouter();
const loading = ref(false);
const menus = ref<InformationMenu[]>([]);

/**
 * 子应用只渲染页面主体：菜单由宿主（微前端壳）提供。
 * 直接访问子应用时按路径匹配菜单，不再自绘侧边导航。
 */
const activeMenu = computed(
  () => findMenuByPath(menus.value, route.path) || (route.path === '/' ? firstPageMenu(menus.value[0]) : undefined),
);
const emptyDescription = computed(() => {
  if (loading.value) {
    return '正在加载信息采集页面';
  }
  if (!activeMenu.value) {
    return `当前路径不属于信息采集子应用：${route.path}`;
  }
  return '信息采集页面未注册';
});

onMounted(loadMenus);

watch(
  () => route.path,
  () => {
    if (menus.value.length === 0 && Session.getToken()) {
      void loadMenus();
    }
  },
);

async function loadMenus() {
  if (!Session.getToken()) {
    sessionStorage.setItem(LOGIN_REDIRECT_KEY, route.fullPath);
    await router.replace('/login');
    return;
  }
  loading.value = true;
  try {
    const response = await get<InformationMenu[]>('/authorization/menus/user', {
      params: { fmt: 'tree', appCode: 'internal-admin' },
    });
    menus.value = normalizeInformationMenus(response || [], (component) =>
      Boolean(resolveInformationComponent(component)),
    );
    const selected = activeMenu.value;
    if (selected?.path && route.path === '/') {
      await router.replace({ path: selected.path, query: route.query });
    }
  } finally {
    loading.value = false;
  }
}

function firstPageMenu(menu?: InformationMenu): InformationMenu | undefined {
  if (!menu) {
    return undefined;
  }
  if (resolveInformationComponent(menu.component)) {
    return menu;
  }
  for (const child of menu.children || []) {
    const page = firstPageMenu(child);
    if (page) {
      return page;
    }
  }
  return undefined;
}

function findMenuByPath(source: InformationMenu[], path: string): InformationMenu | undefined {  for (const menu of source) {
    if (menu.path === path) {
      return menu;
    }
    const child = findMenuByPath(menu.children || [], path);
    if (child) {
      return child;
    }
  }
  return undefined;
}
</script>

<style scoped>
.information-page-only {
  min-height: 100vh;
  background: var(--el-bg-color-page);
}
</style>
