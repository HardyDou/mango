import { createRouter, createWebHashHistory } from 'vue-router';
import { captureProviderCallbackBeforeHashRouter } from '@mango/auth';

captureProviderCallbackBeforeHashRouter();

export const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', name: 'InformationStandalone', component: () => import('./StandaloneRoot.vue') },
    { path: '/home', name: 'InformationLoginLanding', component: () => import('./StandaloneRoot.vue') },
    { path: '/login', name: 'Login', component: () => import('@mango/auth').then((m) => m.LoginView) },
    {
      path: '/provider-callback',
      name: 'ProviderCallback',
      component: () => import('@mango/auth').then((m) => m.ProviderCallbackView),
    },
    { path: '/:pathMatch(.*)*', name: 'InformationStandaloneMenu', component: () => import('./StandaloneRoot.vue') },
  ],
});

export default router;
