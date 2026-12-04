import type { App as VueApp } from 'vue';
import { createPinia } from 'pinia';
import { createI18n } from 'vue-i18n';
import ElementPlus from 'element-plus';
import zhCn from 'element-plus/es/locale/lang/zh-cn';
import * as ElementPlusIconsVue from '@element-plus/icons-vue';
import { createMangoHttpClient, registerUnauthorizedHandler, Session, setRequestBaseUrl } from '@mango/common';
import { installMangoAuth } from '@mango/auth';
import { MANGO_HTTP_CLIENT_KEY, type MangoAppRuntime } from '@mango/app-runtime';
import { bindMangoRuntimeTheme, createMangoWujieVueApp } from '@mango/app-runtime/vue-micro';
import 'element-plus/dist/index.css';
import '@mango/common/theme/index.scss';
import '@mango/common/style.css';
import '@mango/auth/style.css';
import '@mango/information/style.css';
import RuntimeRoot from './App.vue';
import router from './router';
import { registerInformationAppPages } from './pageRegistration';

let standaloneHttpClient: ReturnType<typeof createMangoHttpClient> | undefined;

function getStandaloneHttpClient() {
  standaloneHttpClient ||= createMangoHttpClient({
    baseUrl: '/api',
    getAccessToken: () => Session.getToken?.() || '',
    getTenantId: () => (Session.get('userInfo') || {}).tenantId ?? Session.get('tenantId'),
    onUnauthorized: () => router.push('/login'),
  });
  return standaloneHttpClient;
}

function installCommon(appInstance: VueApp, runtime?: MangoAppRuntime) {
  registerInformationAppPages();
  installMangoAuth(appInstance, {
    login: {
      brand: { title: 'Mango 信息采集', subtitle: '信息采集与表单托管' },
      defaults: {
        tenantCode: 'default',
        actorType: 'INTERNAL_USER',
        partyType: 'INTERNAL_ORG',
        // 登录时作为 appCode 提交，缺省会让后端报「应用编码不能为空」
        appCode: (import.meta.env.VITE_APP_CODE as string | undefined)?.trim() || 'internal-admin',
        redirectPath: '/home',
      },
    },
  });
  for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
    appInstance.component(key, component);
  }
  appInstance.use(ElementPlus, { locale: zhCn });
  appInstance.use(createPinia());
  appInstance.use(
    createI18n({
      legacy: false,
      locale: 'zh-cn',
      fallbackLocale: 'zh-cn',
      messages: { 'zh-cn': {} },
    }),
  );
  const httpClient = runtime?.httpClient || getStandaloneHttpClient();
  appInstance.provide(MANGO_HTTP_CLIENT_KEY, httpClient);
}

createMangoWujieVueApp({
  standaloneRoot: () => import('./StandaloneRoot.vue'),
  standaloneRouter: router,
  runtimeRoot: RuntimeRoot,
  install: installCommon,
  onStandaloneReady() {
    registerUnauthorizedHandler(async () => {
      await router.push('/login');
    });
  },
  onMicroReady(runtime) {
    const unbindTheme = bindMangoRuntimeTheme(runtime);
    setRequestBaseUrl(runtime?.apiBaseUrl || '/api');
    registerUnauthorizedHandler(async () => {
      runtime?.eventBus.emit('unauthorized');
    });
    return unbindTheme;
  },
});
