<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { enumLabel } from '@/i18n'
import { addStoreArrival, fetchStockReport, fetchStore, fetchStoreStatistics } from '@/api/store.api'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import AppInput from '@/components/ui/AppInput.vue'
import AppModal from '@/components/ui/AppModal.vue'
import AppTextarea from '@/components/ui/AppTextarea.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import StatCard from '@/components/ui/StatCard.vue'
import type { StockReportResponse, StoreResponse, StoreStatisticsResponse } from '@/types/api'
import { apiError, isoDate, money, statusTone } from '@/utils/format'

const { t } = useI18n()
const items = ref<StoreResponse[]>([])
const stats = ref<StoreStatisticsResponse | null>(null)
const loading = ref(false)
const exporting = ref(false)
const error = ref('')

const arrivalOpen = ref(false)
const arrivalSaving = ref(false)
const arrivalError = ref('')
const selected = ref<StoreResponse | null>(null)
const arrivalForm = reactive({
  quantity: '',
  dateOfArrival: '',
  comment: '',
})

async function loadStore() {
  loading.value = true
  error.value = ''
  try {
    const [storeRes, statsRes] = await Promise.all([
      fetchStore(),
      fetchStoreStatistics().catch(() => null),
    ])
    items.value = storeRes.data || []
    stats.value = statsRes?.data || null
  } catch (e) {
    error.value = apiError(e, 'errors.loadStore')
  } finally {
    loading.value = false
  }
}

function openArrival(row: StoreResponse) {
  selected.value = row
  arrivalForm.quantity = ''
  arrivalForm.dateOfArrival = new Date().toISOString().slice(0, 10)
  arrivalForm.comment = ''
  arrivalError.value = ''
  arrivalOpen.value = true
}

async function saveArrival() {
  if (!selected.value) return
  if (!arrivalForm.quantity || Number(arrivalForm.quantity) <= 0) {
    arrivalError.value = t('errors.quantityRequired')
    return
  }
  arrivalSaving.value = true
  arrivalError.value = ''
  try {
    await addStoreArrival(selected.value.storeId, {
      quantity: Number(arrivalForm.quantity),
      dateOfArrival: arrivalForm.dateOfArrival || undefined,
      comment: arrivalForm.comment.trim() || undefined,
    })
    arrivalOpen.value = false
    await loadStore()
  } catch (e) {
    arrivalError.value = apiError(e, 'errors.addArrivalFailed')
  } finally {
    arrivalSaving.value = false
  }
}

async function exportExcel() {
  exporting.value = true
  error.value = ''
  try {
    const [{ default: writeXlsxFile }, res] = await Promise.all([
      import('write-excel-file/browser'),
      fetchStockReport(),
    ])
    const rows = res.data || []
    const sum = (pick: (r: StockReportResponse) => number | undefined) =>
      rows.reduce((s, r) => s + Number(pick(r) ?? 0), 0)
    const today = isoDate(new Date())
    const header = (value: string) => ({
      value,
      fontWeight: 'bold' as const,
      backgroundColor: '#E5E7EB',
      borderStyle: 'thin' as const,
      align: 'center' as const,
    })
    const cell = { borderStyle: 'thin' as const }
    const qty = (value: number, bold = false) => ({
      ...cell,
      value,
      type: Number,
      format: '#,##0.##',
      align: 'center' as const,
      ...(bold ? { fontWeight: 'bold' as const } : {}),
    })

    await writeXlsxFile(
      [
        [{ value: t('store.excelTitle'), fontWeight: 'bold', fontSize: 14, columnSpan: 6 }, null, null, null, null, null],
        [{ value: t('store.excelDate', { date: today }), columnSpan: 6 }, null, null, null, null, null],
        [],
        [
          header('№'),
          header(t('store.excelProduct')),
          header(t('store.inStore')),
          header(t('store.inCourier')),
          header(t('store.inOrders')),
          header(t('store.grandTotal')),
        ],
        ...rows.map((r, i) => [
          { ...cell, value: i + 1, type: Number, align: 'center' as const },
          { ...cell, value: r.productName || t('common.empty') },
          qty(Number(r.storeQuantity ?? 0)),
          qty(Number(r.courierQuantity ?? 0)),
          qty(Number(r.ordersQuantity ?? 0)),
          qty(Number(r.totalQuantity ?? 0), true),
        ]),
        [
          { ...cell, value: t('common.total'), fontWeight: 'bold', columnSpan: 2 },
          null,
          qty(sum((r) => r.storeQuantity), true),
          qty(sum((r) => r.courierQuantity), true),
          qty(sum((r) => r.ordersQuantity), true),
          qty(sum((r) => r.totalQuantity), true),
        ],
      ],
      {
        sheet: t('store.title'),
        columns: [{ width: 6 }, { width: 36 }, { width: 14 }, { width: 14 }, { width: 14 }, { width: 14 }],
      },
    ).toFile(`ombor_qoldiq_${today}.xlsx`)
  } catch (e) {
    error.value = apiError(e, 'errors.exportFailed')
  } finally {
    exporting.value = false
  }
}

onMounted(loadStore)
</script>

<template>
  <div>
    <PageHeader :title="t('store.title')" :subtitle="t('store.subtitle')">
      <template #actions>
        <AppButton variant="success" :loading="exporting" @click="exportExcel">
          <AppIcon v-if="!exporting" name="download" class="size-4.5" />
          {{ t('store.exportExcel') }}
        </AppButton>
        <RouterLink
          to="/admin/store-history"
          class="inline-flex items-center gap-2 rounded-lg border border-gray-200 bg-white px-4 py-2.5 text-theme-sm font-medium text-gray-700 hover:bg-gray-50 dark:border-gray-800 dark:bg-white/5 dark:text-gray-300 dark:hover:bg-white/10"
        >
          <AppIcon name="history" class="size-4.5" />
          {{ t('nav.storeHistory') }}
        </RouterLink>
      </template>
    </PageHeader>

    <div
      v-if="error"
      class="mb-4 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      {{ error }}
    </div>

    <div v-if="stats" class="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <StatCard :label="t('store.totalProducts')" :value="stats.totalProducts ?? 0" />
      <StatCard :label="t('store.totalQuantity')" :value="stats.totalQuantity ?? 0" />
      <StatCard :label="t('store.totalCost')" :value="money(stats.totalCostSum)" />
      <StatCard :label="t('store.todayArrival')" :value="stats.todayAddedQuantity ?? 0" />
    </div>

    <h2 class="mb-3 text-lg font-semibold text-gray-800 dark:text-white/90">{{ t('store.list') }}</h2>
    <DataTable
      :loading="loading"
      :empty="!loading && !items.length ? t('store.empty') : undefined"
    >
      <template #head>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.product') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.price') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.cost') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.quantity') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.amount') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('store.arrivalDate') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.status') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.actions') }}</th>
      </template>
      <tr v-for="row in items" :key="row.storeId">
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ row.productName || t('common.empty') }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ money(row.productPrice) }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ money(row.productPriceCost) }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ row.storeQuantity ?? 0 }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ money(row.storeTotalAmount) }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ row.storeDateOfArrival || t('common.empty') }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <AppBadge :tone="statusTone(row.storeStatus)">{{ enumLabel('status', row.storeStatus, t('common.empty')) }}</AppBadge>
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <AppButton size="sm" @click="openArrival(row)">{{ t('store.arrival') }}</AppButton>
        </td>
      </tr>
    </DataTable>

    <AppModal
      :open="arrivalOpen"
      :title="t('store.arrivalTitle', { name: selected?.productName || '' })"
      @close="arrivalOpen = false"
    >
      <div
        v-if="arrivalError"
        class="mb-3 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
      >
        {{ arrivalError }}
      </div>
      <form class="space-y-3" @submit.prevent="saveArrival">
        <AppInput v-model="arrivalForm.quantity" :label="t('common.quantity')" type="number" />
        <AppInput v-model="arrivalForm.dateOfArrival" :label="t('common.date')" type="date" />
        <AppTextarea v-model="arrivalForm.comment" :label="t('common.comment')" />
        <div class="flex justify-end gap-2">
          <AppButton type="button" variant="secondary" @click="arrivalOpen = false">
            {{ t('common.cancel') }}
          </AppButton>
          <AppButton type="submit" :loading="arrivalSaving">{{ t('common.save') }}</AppButton>
        </div>
      </form>
    </AppModal>
  </div>
</template>
