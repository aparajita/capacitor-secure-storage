import { createRouter, createWebHistory } from '@ionic/vue-router'
import type { RouteComponent, RouteRecordRaw } from 'vue-router'

import Home from '../views/home-view.vue'

async function loadTests(): Promise<RouteComponent> {
  const module = await import('../views/test-view.vue')

  // typescript-eslint cannot type a .vue import
  // eslint-disable-next-line @typescript-eslint/no-unsafe-return
  return module.default
}

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    // typescript-eslint cannot type a .vue import
    // eslint-disable-next-line @typescript-eslint/no-unsafe-assignment
    component: import.meta.env.VITE_RUN_TESTS === 'true' ? loadTests : Home,
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

export default router
