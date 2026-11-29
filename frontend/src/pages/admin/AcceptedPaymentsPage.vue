<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { fetchCashPage, fetchCashSummary } from '@/api/cashRegister.api'
import { fetchCouriers } from '@/api/users.api'
import AppButton from '@/components/ui/AppButton.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import DateInput from '@/components/ui/DateInput.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import PaginationBar from '@/components/ui/PaginationBar.vue'
import PeriodSwiper from '@/components/ui/PeriodSwiper.vue'
import StatCard from '@/components/ui/StatCard.vue'
import type { CashRegisterResponse, CashSummaryResponse, UserResponse } from '@/types/api'
import { apiError, dateTime, isoDate, money } from '@/utils/format'

/** 0 = all rows */
const PAGE_SIZES = [10, 20, 30, 50, 100, 0]
const REFRESH_MS = 30_000

const { t } = useI18n()

const monthStart = () => {
  const now = new Date()
  return isoDate(new Date(now.getFullYear(), now.getMonth(), 1))
}

const couriers = ref<UserResponse[]>([])
const courierId = ref('')
const from = ref(monthStart())
const to = ref(isoDate(new Date()))
const page = ref(0)
const size = ref('100')

const rows = ref<CashRegisterResponse[]>([])
const summary = ref<CashSummaryResponse | null>(null)
const totalPages = ref(0)
const totalElements = ref(0)
const loading = ref(false)
const exporting = ref(false)
const error = ref('')
const updatedAt = ref<Date | null>(null)

const isCurrentMonth = computed(() => from.value === monthStart() && to.value === isoDate(new Date()))
const isLive = computed(() => !to.value || to.value >= isoDate(new Date()))
const rangeInvalid = computed(() => !!from.value && !!to.value && from.value > to.value)
const updatedLabel = computed(() =>
  updatedAt.value
    ? updatedAt.value.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
    : '',
)
const courierName = computed(
  () => couriers.value.find((c) => String(c.id) === courierId.value)?.fullName || '',
)
const couriersWithPayments = computed(
  () => (summary.value?.couriers ?? []).filter((c) => c.handedCount > 0).length,
)

function filterParams() {
  return {
    courierId: courierId.value ? Number(courierId.value) : undefined,
    from: from.value || undefined,
    to: to.value || undefined,
  }
}

let loadSeq = 0
async function load(silent = false) {
  if (rangeInvalid.value) {
    error.value = t('errors.dateRangeInvalid')
    return
  }
  const seq = ++loadSeq
  if (!silent) loading.value = true
  error.value = ''
  try {
    const [pageRes, summaryRes] = await Promise.all([
      fetchCashPage({ ...filterParams(), status: 'ON_ADMIN', page: page.value, size: Number(size.value) }),
      fetchCashSummary(filterParams()),
    ])
    if (seq !== loadSeq) return
    rows.value = pageRes.data || []
    totalPages.value = pageRes.meta?.totalPages ?? 1
    totalElements.value = pageRes.meta?.totalElements ?? rows.value.length
    summary.value = summaryRes.data
    updatedAt.value = new Date()
  } catch (e) {
    if (seq === loadSeq) error.value = apiError(e, 'errors.loadCash')
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

watch([courierId, from, to, size], () => {
  page.value = 0
  void load()
})

function goToPage(p: number) {
  page.value = p
  void load()
}

function resetToCurrentMonth() {
  from.value = monthStart()
  to.value = isoDate(new Date())
}

async function exportExcel() {
  if (rangeInvalid.value) {
    error.value = t('errors.dateRangeInvalid')
    return
  }
  exporting.value = true
  error.value = ''
  try {
    const [{ default: writeXlsxFile }, res] = await Promise.all([
      import('write-excel-file/browser'),
      fetchCashPage({ ...filterParams(), status: 'ON_ADMIN', page: 0, size: 0 }),
    ])
    const all = res.data || []
    const totalSum = all.reduce((s, r) => s + Number(r.orderTotalSum ?? 0), 0)
    const period = `${dateTime(from.value) || '…'} — ${dateTime(to.value) || '…'}`
    const who = courierName.value || t('acceptedPayments.allCouriers')
    const COLS = 7
    const pad = (n: number) => Array(n).fill(null) as null[]
    const header = (value: string) => ({
      value,
      fontWeight: 'bold' as const,
      backgroundColor: '#E5E7EB',
      borderStyle: 'thin' as const,
      align: 'center' as const,
    })
    const cell = { borderStyle: 'thin' as const }

    await writeXlsxFile(
      [
        [{ value: t('acceptedPayments.excelTitle'), fontWeight: 'bold', fontSize: 14, columnSpan: COLS }, ...pad(COLS - 1)],
        [{ value: `${t('common.courier')}: ${who}`, columnSpan: COLS }, ...pad(COLS - 1)],
        [{ value: t('cash.excelPeriod', { period }), columnSpan: COLS }, ...pad(COLS - 1)],
        [],
        [
          header('№'),
          header(t('common.courier')),
          header(t('common.order')),
          header(t('cash.deliveredAt')),
          header(t('cash.acceptedAt')),
          header(t('common.amount')),
          header(t('common.comment')),
        ],
        ...all.map((r, i) => [
          { ...cell, value: i + 1, type: Number, align: 'center' as const },
          { ...cell, value: r.courierName || '' },
          { ...cell, value: r.orderId ? `#${r.orderId}` : '', align: 'center' as const },
          { ...cell, value: dateTime(r.createdAt), align: 'center' as const },
          { ...cell, value: dateTime(r.dateTime), align: 'center' as const },
          { ...cell, value: Number(r.orderTotalSum ?? 0), type: Number, format: '#,##0' },
          { ...cell, value: r.comment || '' },
        ]),
        [
          { ...cell, value: t('common.total'), fontWeight: 'bold', columnSpan: 5 },
          ...pad(4),
          { ...cell, value: totalSum, type: Number, format: '#,##0', fontWeight: 'bold' },
          { ...cell },
        ],
      ],
      {
        sheet: t('acceptedPayments.title'),
        columns: [{ width: 6 }, { width: 26 }, { width: 12 }, { width: 18 }, { width: 18 }, { width: 18 }, { width: 34 }],
      },
    ).toFile(`qabul_qilingan_tolovlar_${from.value || 'all'}_${to.value || 'all'}.xlsx`)
  } catch (e) {
    error.value = apiError(e, 'errors.exportFailed')
  } finally {
    exporting.value = false
  }
}

let timer: ReturnType<typeof setInterval> | undefined
onMounted(async () => {
  timer = setInterval(() => {
    if (!document.hidden && isLive.value) void load(true)
  }, REFRESH_MS)
  try {
    couriers.value = (await fetchCouriers()).data || []
  } catch (e) {
    error.value = apiError(e, 'errors.loadData')
  }
  void load()
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<template>
  <div>
    <PageHeader :title="t('acceptedPayments.title')" :subtitle="t('acceptedPayments.subtitle')">
      <template #actions>
        <RouterLink
          to="/admin/cash-register"
          class="inline-flex items-center gap-2 rounded-lg border border-gray-200 bg-white px-4 py-2.5 text-theme-sm font-medium text-gray-700 hover:bg-gray-50 dark:border-gray-800 dark:bg-white/5 dark:text-gray-300 dark:hover:bg-white/10"
        >
          <AppIcon name="cash" class="size-4.5" />
          {{ t('nav.cash') }}
        </RouterLink>
        <AppButton variant="success" :loading="exporting" :disabled="rangeInvalid" @click="exportExcel">
          <AppIcon v-if="!exporting" name="download" class="size-4.5" />
          {{ t('acceptedPayments.exportExcel') }}
        </AppButton>
      </template>
    </PageHeader>

    <div class="mb-4 rounded-2xl border border-gray-200 bg-white p-4 shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
      <div class="flex flex-wrap items-end gap-3">
        <AppSelect v-model="courierId" icon="user" :label="t('common.courier')" class="min-w-56">
          <option value="">{{ t('acceptedPayments.allCouriers') }}</option>
          <option v-for="c in couriers" :key="c.id" :value="String(c.id)">{{ c.fullName }}</option>
        </AppSelect>
        <DateInput v-model="from" icon="calendar" :label="t('common.from')" class="w-44" />
        <DateInput v-model="to" icon="calendar" :label="t('common.to')" class="w-44" />
        <AppButton v-if="!isCurrentMonth" variant="secondary" @click="resetToCurrentMonth">
          <AppIcon name="calendar" class="size-4.5" />
          {{ t('saleLogs.currentMonth') }}
        </AppButton>
        <div class="ml-auto flex items-center gap-2 pb-3 text-theme-xs text-gray-500 dark:text-gray-400">
          <span class="relative flex size-2.5">
            <span v-if="isLive" class="absolute inline-flex size-full animate-ping rounded-full bg-success-500 opacity-60" />
            <span class="relative inline-flex size-2.5 rounded-full" :class="isLive ? 'bg-success-500' : 'bg-gray-300 dark:bg-gray-600'" />
          </span>
          <span v-if="isLive">{{ t('saleLogs.live') }}</span>
          <span v-if="updatedLabel">· {{ t('saleLogs.updatedAt', { time: updatedLabel }) }}</span>
        </div>
      </div>
    </div>

    <PeriodSwiper v-model:from="from" v-model:to="to" class="mb-4" />

    <div
      v-if="error"
      class="mb-4 flex items-center gap-2 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      <AppIcon name="alert" class="size-4.5" />
      {{ error }}
    </div>

    <div class="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-3">
      <StatCard
        :label="t('acceptedPayments.acceptedSum')"
        :value="money(summary?.handedSum)"
        :hint="courierName || t('acceptedPayments.allCouriers')"
        tone="success"
        icon="cash"
      />
      <StatCard
        :label="t('acceptedPayments.ordersCount')"
        :value="summary?.handedCount ?? 0"
        :hint="t('acceptedPayments.inPeriod')"
        tone="brand"
        icon="orders"
      />
      <StatCard
        :label="t('acceptedPayments.couriersCount')"
        :value="couriersWithPayments"
        :hint="t('acceptedPayments.couriersHint')"
        tone="purple"
        icon="truck"
      />
    </div>

    <div class="mb-3 flex flex-wrap items-center justify-between gap-3">
      <h2 class="flex items-center gap-2 text-lg font-semibold text-gray-800 dark:text-white/90">
        <AppIcon name="check" class="text-success-500" />
        {{ t('acceptedPayments.list') }}
      </h2>
      <AppSelect v-model="size" class="w-28">
        <option v-for="s in PAGE_SIZES" :key="s" :value="String(s)">{{ s ? s : t('common.all') }}</option>
      </AppSelect>
    </div>

    <DataTable
      :loading="loading && !rows.length"
      :empty="!loading && !rows.length ? t('acceptedPayments.empty') : undefined"
    >
      <template #head>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.courier') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.order') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('cash.deliveredAt') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('cash.acceptedAt') }}</th>
        <th class="px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.amount') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.comment') }}</th>
      </template>
      <tr v-for="r in rows" :key="r.id">
        <td class="px-5 py-3 text-theme-sm font-medium text-gray-800 dark:text-white/90">{{ r.courierName || t('common.empty') }}</td>
        <td class="px-5 py-3 text-theme-sm">
          <RouterLink :to="`/admin/orders/${r.orderId}`" class="font-medium text-brand-500 hover:text-brand-600 hover:underline">
            #{{ r.orderId }}
          </RouterLink>
        </td>
        <td class="whitespace-nowrap px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ dateTime(r.createdAt) || t('common.empty') }}</td>
        <td class="whitespace-nowrap px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ dateTime(r.dateTime) || t('common.empty') }}</td>
        <td class="whitespace-nowrap px-5 py-3 text-right text-theme-sm font-semibold text-gray-800 dark:text-white/90">{{ money(r.orderTotalSum) }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-600 dark:text-gray-400">{{ r.comment || t('common.empty') }}</td>
      </tr>
    </DataTable>

    <PaginationBar
      :page="page"
      :total-pages="totalPages"
      :total-elements="totalElements"
      :loading="loading"
      @update:page="goToPage"
    />
  </div>
</template>
