<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, RouterLink, RouterView } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/stores/auth.store'
import AppIcon from '@/components/ui/AppIcon.vue'
import BrandMark from '@/components/ui/BrandMark.vue'
import BrandName from '@/components/ui/BrandName.vue'
import NavIcon from '@/components/ui/NavIcon.vue'
import ThemeToggle from '@/components/layout/ThemeToggle.vue'
import LocaleSwitcher from '@/components/layout/LocaleSwitcher.vue'
import UserMenu from '@/components/layout/UserMenu.vue'

const auth = useAuthStore()
const route = useRoute()
const { t } = useI18n()
const mobileOpen = ref(false)
const collapsed = ref(false)

const navGroups = computed(() => [
  {
    label: t('nav.groupMain'),
    items: [
      { to: '/admin/dashboard', label: t('nav.main'), icon: 'dashboard' },
      { to: '/admin/statistics', label: t('nav.statistics'), icon: 'stats' },
    ],
  },
  {
    label: t('nav.groupSales'),
    items: [
      { to: '/admin/orders', label: t('nav.orders'), icon: 'orders' },
      { to: '/admin/sale-logs', label: t('nav.saleLogs'), icon: 'sales' },
      { to: '/admin/couriers', label: t('nav.couriers'), icon: 'courier' },
      { to: '/admin/customers', label: t('nav.customers'), icon: 'customers' },
    ],
  },
  {
    label: t('nav.groupFinance'),
    items: [
      { to: '/admin/cash-register', label: t('nav.cash'), icon: 'cash' },
      { to: '/admin/courier-reports', label: t('nav.courierReports'), icon: 'report' },
      { to: '/admin/accepted-payments', label: t('nav.acceptedPayments'), icon: 'arrivals' },
    ],
  },
  {
    label: t('nav.groupStore'),
    items: [
      { to: '/admin/products', label: t('nav.products'), icon: 'products' },
      { to: '/admin/store', label: t('nav.store'), icon: 'store' },
      { to: '/admin/store-history', label: t('nav.storeHistory'), icon: 'arrivals' },
      { to: '/admin/courier-stock', label: t('nav.courierStock'), icon: 'courier' },
      { to: '/admin/courier-transfers', label: t('nav.courierTransfers'), icon: 'transfers' },
      { to: '/admin/inventory', label: t('nav.inventory'), icon: 'inventory' },
    ],
  },
  {
    label: t('nav.groupSettings'),
    items: [
      { to: '/admin/users', label: t('nav.users'), icon: 'users' },
      { to: '/admin/categories', label: t('nav.categories'), icon: 'categories' },
      { to: '/admin/locations', label: t('nav.locations'), icon: 'locations' },
      { to: '/admin/audit-logs', label: t('nav.auditLogs'), icon: 'audit' },
    ],
  },
])

function isActive(to: string) {
  return route.path === to || route.path.startsWith(`${to}/`)
}

const pageTitle = computed(() => {
  if (route.path.startsWith('/admin/profile')) return t('nav.profile')
  if (route.path.match(/^\/admin\/couriers\/\d+/)) return t('couriers.detailTitle')
  if (route.path.match(/^\/admin\/inventory\/\d+/)) return t('inventory.detailTitle')
  const items = navGroups.value.flatMap((group) => group.items)
  return items.find((n) => isActive(n.to))?.label || t('app.adminPanel')
})

onMounted(() => {
  auth.loadMe().catch(() => undefined)
})
</script>

<template>
  <div class="flex h-dvh overflow-hidden bg-gray-50 dark:bg-gray-900">
    <div
      v-if="mobileOpen"
      class="fixed inset-0 z-40 bg-gray-900/50 xl:hidden"
      @click="mobileOpen = false"
    />

    <aside
      class="fixed top-0 left-0 z-50 flex h-dvh flex-col overflow-y-auto border-r border-gray-200 bg-white px-4 transition-all duration-300 xl:static xl:shrink-0 dark:border-gray-800 dark:bg-gray-dark"
      :class="[
        mobileOpen ? 'translate-x-0' : '-translate-x-full xl:translate-x-0',
        collapsed ? 'w-[90px]' : 'w-[290px]',
      ]"
    >
      <div
        class="flex transition-all duration-300"
        :class="collapsed ? 'flex-col items-center gap-3 pt-6 pb-5' : 'items-center justify-between gap-2 pt-6 pb-6'"
      >
        <RouterLink
          to="/admin/dashboard"
          class="group flex min-w-0 items-center gap-2.5 rounded-xl focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40"
          :title="t('app.name')"
          :aria-label="t('app.name')"
        >
          <BrandMark class="size-10 shrink-0 text-brand-500 transition group-hover:text-brand-600" />
          <BrandName v-if="!collapsed" class="truncate text-xl" />
        </RouterLink>
        <button
          class="hidden size-10 shrink-0 items-center justify-center rounded-xl border border-gray-200/80 text-gray-500 transition hover:bg-gray-100 hover:text-gray-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40 xl:inline-flex dark:border-gray-800 dark:text-gray-400 dark:hover:bg-white/5 dark:hover:text-gray-200"
          type="button"
          :aria-expanded="!collapsed"
          :aria-label="collapsed ? 'Expand sidebar' : 'Collapse sidebar'"
          :title="collapsed ? 'Expand sidebar' : 'Collapse sidebar'"
          @click="collapsed = !collapsed"
        >
          <svg
            v-if="collapsed"
            class="size-5"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
            aria-hidden="true"
          >
            <rect x="3" y="4" width="18" height="16" rx="2" />
            <path d="M9 4v16" />
            <path d="M13 10l2 2-2 2" />
          </svg>
          <svg
            v-else
            class="size-5"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
            aria-hidden="true"
          >
            <rect x="3" y="4" width="18" height="16" rx="2" />
            <path d="M9 4v16" />
            <path d="M15 10l-2 2 2 2" />
          </svg>
        </button>
      </div>

      <nav class="mb-6 flex flex-col gap-6">
        <div v-for="group in navGroups" :key="group.label">
          <h3
            class="mb-4 text-xs uppercase leading-5 text-gray-400"
            :class="collapsed ? 'text-center' : ''"
          >
            {{ collapsed ? '•' : group.label }}
          </h3>
          <ul class="flex flex-col gap-1">
            <li v-for="item in group.items" :key="item.to">
              <RouterLink
                :to="item.to"
                class="menu-item group"
                :class="[
                  collapsed ? 'justify-center px-2' : '',
                  isActive(item.to) ? 'menu-item-active' : 'menu-item-inactive',
                ]"
                :title="item.label"
                @click="mobileOpen = false"
              >
                <NavIcon :name="item.icon" :active="isActive(item.to)" />
                <span v-if="!collapsed">{{ item.label }}</span>
              </RouterLink>
            </li>
          </ul>
        </div>
      </nav>
    </aside>

    <div class="flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden">
      <header
        class="z-30 flex w-full shrink-0 border-b border-gray-200 bg-white px-4 py-3 md:px-6 dark:border-gray-800 dark:bg-gray-dark"
      >
        <div class="flex w-full items-center justify-between gap-3">
          <div class="flex items-center gap-3">
            <button
              class="rounded-lg border border-gray-200 p-2 text-gray-600 xl:hidden dark:border-gray-800 dark:text-gray-400"
              type="button"
              @click="mobileOpen = true"
            >
              ☰
            </button>
            <div>
              <p class="text-theme-xs text-gray-400">{{ t('app.adminPanel') }}</p>
              <h2 class="text-theme-sm font-semibold text-gray-800 dark:text-white/90">{{ pageTitle }}</h2>
            </div>
          </div>

          <div class="flex items-center gap-2 sm:gap-3">
            <RouterLink
              to="/admin/cash-register"
              class="inline-flex h-10 items-center gap-2 rounded-lg bg-brand-500 px-3 text-theme-sm font-medium text-white shadow-theme-xs transition hover:bg-brand-600 sm:px-4"
              :title="t('nav.cash')"
            >
              <AppIcon name="cash" class="size-5" />
              <span class="hidden sm:inline">{{ t('nav.cash') }}</span>
            </RouterLink>
            <RouterLink
              to="/admin/orders/create"
              class="inline-flex h-10 items-center gap-2 rounded-lg bg-success-500 px-3 text-theme-sm font-medium text-white shadow-theme-xs transition hover:bg-success-600 sm:px-4"
              :title="t('nav.createOrder')"
            >
              <svg
                class="size-5 shrink-0"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <path d="M3 9.5H21L19.2 18.6C19.02 19.42 18.29 20 17.45 20H6.55C5.71 20 4.98 19.42 4.8 18.6L3 9.5Z" />
                <path d="M8 9.5L11 4M16 9.5L13 4" />
                <path d="M9.5 13.5V16.5M14.5 13.5V16.5" />
              </svg>
              <span class="hidden sm:inline">{{ t('nav.createOrder') }}</span>
            </RouterLink>
            <LocaleSwitcher />
            <ThemeToggle />
            <UserMenu />
          </div>
        </div>
      </header>

      <main class="min-h-0 flex-1 overflow-y-auto overflow-x-hidden">
        <div class="mx-auto w-full max-w-screen-2xl p-4 md:p-6 xl:max-w-[1680px] 2xl:max-w-[1920px]">
          <RouterView />
        </div>
      </main>
    </div>
  </div>
</template>
