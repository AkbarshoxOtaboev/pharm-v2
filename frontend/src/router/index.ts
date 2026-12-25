import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth.store'
import type { Role } from '@/types/api'

declare module 'vue-router' {
  interface RouteMeta {
    public?: boolean
    roles?: Role[]
  }
}

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/pages/LoginPage.vue'),
      meta: { public: true },
    },
    {
      path: '/',
      redirect: () => {
        const auth = useAuthStore()
        return auth.isAuthenticated ? auth.homePath : '/login'
      },
    },
    {
      path: '/admin',
      component: () => import('@/layouts/AdminLayout.vue'),
      meta: { roles: ['ADMIN'] },
      children: [
        {
          path: 'dashboard',
          name: 'admin-dashboard',
          component: () => import('@/pages/admin/DashboardPage.vue'),
        },
        {
          path: 'statistics',
          name: 'admin-statistics',
          component: () => import('@/pages/admin/StatisticsPage.vue'),
        },
        {
          path: 'orders',
          name: 'admin-orders',
          component: () => import('@/pages/admin/OrdersPage.vue'),
        },
        {
          path: 'orders/create',
          name: 'admin-orders-create',
          component: () => import('@/pages/admin/OrderCreatePage.vue'),
        },
        {
          path: 'orders/:id',
          name: 'admin-orders-detail',
          component: () => import('@/pages/admin/OrderDetailPage.vue'),
        },
        {
          path: 'users',
          name: 'admin-users',
          component: () => import('@/pages/admin/UsersPage.vue'),
        },
        {
          path: 'customers',
          name: 'admin-customers',
          component: () => import('@/pages/admin/CustomersPage.vue'),
        },
        {
          path: 'couriers',
          name: 'admin-couriers',
          component: () => import('@/pages/admin/CouriersPage.vue'),
        },
        {
          path: 'couriers/:id',
          name: 'admin-couriers-detail',
          component: () => import('@/pages/admin/CourierDetailPage.vue'),
        },
        {
          path: 'sales-stats',
          redirect: '/admin/statistics',
        },
        {
          path: 'categories',
          name: 'admin-categories',
          component: () => import('@/pages/admin/CategoriesPage.vue'),
        },
        {
          path: 'locations',
          name: 'admin-locations',
          component: () => import('@/pages/admin/LocationsPage.vue'),
        },
        {
          path: 'audit-logs',
          name: 'admin-audit-logs',
          component: () => import('@/pages/admin/AuditLogsPage.vue'),
        },
        {
          path: 'products',
          name: 'admin-products',
          component: () => import('@/pages/admin/ProductsPage.vue'),
        },
        {
          path: 'store',
          name: 'admin-store',
          component: () => import('@/pages/admin/StorePage.vue'),
        },
        {
          path: 'store-history',
          name: 'admin-store-history',
          component: () => import('@/pages/admin/StoreHistoryPage.vue'),
        },
        {
          path: 'courier-stock',
          name: 'admin-courier-stock',
          component: () => import('@/pages/admin/CourierStockPage.vue'),
        },
        {
          path: 'courier-transfers',
          name: 'admin-courier-transfers',
          component: () => import('@/pages/admin/CourierTransfersPage.vue'),
        },
        {
          path: 'inventory',
          name: 'admin-inventory',
          component: () => import('@/pages/admin/InventoryPage.vue'),
        },
        {
          path: 'inventory/:id',
          name: 'admin-inventory-detail',
          component: () => import('@/pages/admin/InventoryDetailPage.vue'),
        },
        {
          path: 'cash-register',
          name: 'admin-cash-register',
          component: () => import('@/pages/admin/CashRegisterPage.vue'),
        },
        {
          path: 'courier-reports',
          name: 'admin-courier-reports',
          component: () => import('@/pages/admin/CourierReportsPage.vue'),
        },
        {
          path: 'accepted-payments',
          name: 'admin-accepted-payments',
          component: () => import('@/pages/admin/AcceptedPaymentsPage.vue'),
        },
        {
          path: 'sale-logs',
          name: 'admin-sale-logs',
          component: () => import('@/pages/admin/SaleLogsPage.vue'),
        },
        {
          path: 'profile',
          name: 'admin-profile',
          component: () => import('@/pages/admin/ProfilePage.vue'),
        },
      ],
    },
    {
      path: '/operator',
      component: () => import('@/layouts/SimpleLayout.vue'),
      meta: { roles: ['OPERATOR'] },
      children: [
        {
          path: 'dashboard',
          name: 'operator-dashboard',
          component: () => import('@/pages/PlaceholderPage.vue'),
          props: { titleKey: 'placeholder.operator' },
        },
      ],
    },
    {
      path: '/courier',
      component: () => import('@/layouts/SimpleLayout.vue'),
      meta: { roles: ['COURIER'] },
      children: [
        {
          path: 'dashboard',
          name: 'courier-dashboard',
          component: () => import('@/pages/PlaceholderPage.vue'),
          props: { titleKey: 'placeholder.courier' },
        },
      ],
    },
    {
      path: '/viewer',
      component: () => import('@/layouts/ViewerLayout.vue'),
      meta: { roles: ['VIEWER'] },
      children: [
        {
          path: '',
          redirect: '/viewer/orders',
        },
        {
          path: 'dashboard',
          redirect: '/viewer/orders',
        },
        {
          path: 'statistics',
          redirect: '/viewer/orders',
        },
        {
          path: 'orders',
          name: 'viewer-orders',
          component: () => import('@/pages/admin/OrdersPage.vue'),
        },
        {
          path: 'orders/:id',
          name: 'viewer-orders-detail',
          component: () => import('@/pages/admin/OrderDetailPage.vue'),
        },
        {
          path: 'sale-logs',
          name: 'viewer-sale-logs',
          component: () => import('@/pages/admin/SaleLogsPage.vue'),
        },
        {
          path: 'store',
          name: 'viewer-store',
          component: () => import('@/pages/admin/StorePage.vue'),
        },
        {
          path: 'courier-stock',
          name: 'viewer-courier-stock',
          component: () => import('@/pages/admin/CourierStockPage.vue'),
        },
        {
          path: 'profile',
          name: 'viewer-profile',
          component: () => import('@/pages/admin/ProfilePage.vue'),
        },
      ],
    },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (auth.isAuthenticated && to.path === '/login') {
      return auth.homePath
    }
    return true
  }
  if (!auth.isAuthenticated) {
    return '/login'
  }
  const roles = to.matched.flatMap((r) => r.meta.roles || [])
  if (roles.length && auth.role && !roles.includes(auth.role)) {
    return auth.homePath
  }
  return true
})

export default router
