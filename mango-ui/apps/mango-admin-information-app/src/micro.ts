import { createApp, type App as VueApp } from 'vue';
import { createMemoryHistory, createRouter, type Router } from 'vue-router';
import ElementPlus from 'element-plus';
import * as ElementPlusIconsVue from '@element-plus/icons-vue';
import 'element-plus/dist/index.css';
import '@mango/common/theme/index.scss';
import '@mango/common/style.css';
import '@mango/auth/style.css';
import '@mango/information/style.css';
import type { MangoAppRuntime } from '@mango/app-runtime';
import { registerInformationAppPages } from './pageRegistration';
import App from './App.vue';

let app: VueApp | undefined;
let router: Router | undefined;

export async function mount(container: HTMLElement, runtime: MangoAppRuntime) {
  container.innerHTML = '<div class="mango-information-root"></div>';
  const root = container.querySelector('.mango-information-root');
  if (!root) {
    return;
  }
  app = createApp(App);
  router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: { render: () => null } }],
  });
  await router.push(runtime.menu?.path || '/');
  await router.isReady();
  registerInformationAppPages();
  app.provide('mangoRuntime', runtime);
  for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
    app.component(key, component);
  }
  app.use(ElementPlus);
  app.use(router);
  app.mount(root);
}

export async function unmount() {
  app?.unmount();
  app = undefined;
  router = undefined;
}

export default { mount, unmount };
