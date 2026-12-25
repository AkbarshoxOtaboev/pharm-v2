<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/stores/auth.store'
import { enumLabel } from '@/i18n'
import { fetchCourierStock, returnStock, transferStock } from '@/api/courierStock.api'
import { fetchProductsInStock } from '@/api/products.api'
import { fetchCouriers } from '@/api/users.api'
import AppButton from '@/components/ui/AppButton.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import AppInput from '@/components/ui/AppInput.vue'
import AppModal from '@/components/ui/AppModal.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import StatCard from '@/components/ui/StatCard.vue'
import type { CourierStockResponse, ProductResponse, UserResponse } from '@/types/api'
import { apiError, isoDate, money } from '@/utils/format'

const { t } = useI18n()
const auth = useAuthStore()
const readOnly = computed(() => auth.role === 'VIEWER')
const couriers = ref<UserResponse[]>([])
const products = ref<ProductResponse[]>([])
const courierId = ref('')
const stock = ref<CourierStockResponse[]>([])
const loading = ref(false)
const exporting = ref(false)
const error = ref('')
const message = ref('')

const transferOpen = ref(false)
const transferError = ref('')
const transferSaving = ref(false)
const transferCourierId = ref('')
const transferQty = reactive<Record<string, string>>({})
const transferSearch = ref('')

const returnOpen = ref(false)
const returnError = ref('')
const returnSaving = ref(false)
const returnForm = reactive({ productId: '', quantity: '' })

const courierName = computed(
  () => couriers.value.find((c) => String(c.id) === courierId.value)?.fullName || '',
)
const returnableStock = computed(() => stock.value.filter((s) => Number(s.quantity) > 0))

function rowTotal(s: CourierStockResponse) {
  return Number(s.quantity ?? 0) + Number(s.inOrders ?? 0)
}

const totals = computed(() => {
  let types = 0
  let free = 0
  let inOrders = 0
  let sum = 0
  let freeSum = 0
  for (const s of stock.value) {
    const total = rowTotal(s)
    if (total > 0) types++
    free += Number(s.quantity ?? 0)
    inOrders += Number(s.inOrders ?? 0)
    sum += total * Number(s.productPrice ?? 0)
    freeSum += Number(s.quantity ?? 0) * Number(s.productPrice ?? 0)
  }
  return { types, free, inOrders, qty: free + inOrders, sum, freeSum, inOrdersSum: sum - freeSum }
})

const transferCourierName = computed(
  () => couriers.value.find((c) => String(c.id) === transferCourierId.value)?.fullName || '',
)
const transferProducts = computed(() => {
  const q = transferSearch.value.trim().toLowerCase()
  return products.value.filter((p) => {
    if (Number(p.storeQuantity ?? 0) <= 0) return false
    if (!q) return true
    return (p.name || '').toLowerCase().includes(q)
  })
})
const transferItems = computed(() =>
  products.value
    .map((p) => ({
      productId: p.id,
      quantity: Number(transferQty[String(p.id)] || 0),
      storeQuantity: Number(p.storeQuantity ?? 0),
    }))
    .filter((item) => item.quantity > 0),
)
const transferExceeds = computed(() =>
  transferItems.value.some((item) => item.quantity > item.storeQuantity),
)

function onCourierQty(productId: number) {
  return Number(stock.value.find((s) => s.productId === productId)?.quantity ?? 0)
}

function setTransferQty(productId: number, raw: string, max: number) {
  const n = Number(raw)
  if (!raw.trim()) {
    transferQty[String(productId)] = ''
    return
  }
  if (!Number.isFinite(n) || n < 0) {
    transferQty[String(productId)] = '0'
    return
  }
  transferQty[String(productId)] = String(Math.min(n, max))
}

const returnItem = computed(() =>
  returnableStock.value.find((s) => String(s.productId) === returnForm.productId),
)
const returnExceeds = computed(
  () => !!returnItem.value && Number(returnForm.quantity) > Number(returnItem.value.quantity ?? 0),
)

async function loadCouriersAndProducts() {
  const [cRes, pRes] = await Promise.all([fetchCouriers(), fetchProductsInStock()])
  couriers.value = cRes.data || []
  products.value = pRes.data || []
  if (!courierId.value && couriers.value.length) {
    courierId.value = String(couriers.value[0].id)
  }
}

async function loadProductsInStock() {
  try {
    const pRes = await fetchProductsInStock()
    products.value = pRes.data || []
  } catch {
    /* keep current list */
  }
}

async function loadStock() {
  if (!courierId.value) {
    stock.value = []
    return
  }
  loading.value = true
  error.value = ''
  try {
    const res = await fetchCourierStock(Number(courierId.value))
    stock.value = res.data || []
  } catch (e) {
    error.value = apiError(e, 'errors.loadStock')
  } finally {
    loading.value = false
  }
}

async function reloadAll() {
  await Promise.all([loadStock(), loadProductsInStock()])
}

watch(courierId, () => {
  message.value = ''
  void loadStock()
})

function resetTransferQty() {
  for (const key of Object.keys(transferQty)) delete transferQty[key]
}

function openTransfer() {
  transferCourierId.value = courierId.value
  transferSearch.value = ''
  resetTransferQty()
  transferError.value = ''
  transferOpen.value = true
}

watch(transferCourierId, async (id) => {
  if (!transferOpen.value) return
  resetTransferQty()
  transferError.value = ''
  if (!id) {
    stock.value = []
    return
  }
  if (id !== courierId.value) courierId.value = id
  else await loadStock()
})

function openReturn() {
  returnForm.productId = ''
  returnForm.quantity = ''
  returnError.value = ''
  returnOpen.value = true
}

async function doTransfer() {
  transferError.value = ''
  if (!transferCourierId.value) {
    transferError.value = t('courierStock.needCourier')
    return
  }
  if (!transferItems.value.length) {
    transferError.value = t('courierStock.needItems')
    return
  }
  if (transferExceeds.value) {
    transferError.value = t('errors.insufficientStock')
    return
  }
  transferSaving.value = true
  try {
    await transferStock({
      courierId: Number(transferCourierId.value),
      items: transferItems.value.map((item) => ({
        productId: item.productId,
        quantity: item.quantity,
      })),
    })
    transferOpen.value = false
    message.value = t('courierStock.transferOk')
    await reloadAll()
  } catch (e) {
    transferError.value = apiError(e, 'errors.transferFailed')
  } finally {
    transferSaving.value = false
  }
}

async function doReturn() {
  returnError.value = ''
  if (!courierId.value || !returnForm.productId || !returnForm.quantity || Number(returnForm.quantity) <= 0) {
    returnError.value = t('errors.courierProductQtyRequired')
    return
  }
  if (returnExceeds.value) {
    returnError.value = t('errors.insufficientStock')
    return
  }
  returnSaving.value = true
  try {
    await returnStock({
      courierId: Number(courierId.value),
      productId: Number(returnForm.productId),
      quantity: Number(returnForm.quantity),
    })
    returnOpen.value = false
    message.value = t('courierStock.returnOk')
    await reloadAll()
  } catch (e) {
    returnError.value = apiError(e, 'errors.returnFailed')
  } finally {
    returnSaving.value = false
  }
}

async function exportExcel() {
  if (!courierId.value) return
  exporting.value = true
  error.value = ''
  try {
    const [{ default: writeXlsxFile }, res] = await Promise.all([
      import('write-excel-file/browser'),
      fetchCourierStock(Number(courierId.value)),
    ])
    const rows = (res.data || []).filter((s) => rowTotal(s) > 0)
    const today = isoDate(new Date())
    const name = courierName.value || String(courierId.value)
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
    const sumCell = (value: number, bold = false) => ({
      ...cell,
      value,
      type: Number,
      format: '#,##0',
      ...(bold ? { fontWeight: 'bold' as const } : {}),
    })
    const sumBy = (pick: (s: CourierStockResponse) => number) =>
      rows.reduce((acc, s) => acc + pick(s), 0)

    await writeXlsxFile(
      [
        [{ value: t('courierStock.excelTitle', { name }), fontWeight: 'bold', fontSize: 14, columnSpan: 8 }, null, null, null, null, null, null, null],
        [{ value: t('courierStock.excelDate', { date: today }), columnSpan: 8 }, null, null, null, null, null, null, null],
        [],
        [
          header('№'),
          header(t('courierStock.excelProduct')),
          header(t('courierStock.onCourier')),
          header(t('courierStock.inOrders')),
          header(t('common.total')),
          header(t('common.unit')),
          header(t('common.price')),
          header(t('common.amount')),
        ],
        ...rows.map((s, i) => [
          { ...cell, value: i + 1, type: Number, align: 'center' as const },
          { ...cell, value: s.productName || t('common.empty') },
          qty(Number(s.quantity ?? 0)),
          qty(Number(s.inOrders ?? 0)),
          qty(rowTotal(s), true),
          { ...cell, value: enumLabel('unitType', s.unitType, ''), align: 'center' as const },
          sumCell(Number(s.productPrice ?? 0)),
          sumCell(rowTotal(s) * Number(s.productPrice ?? 0)),
        ]),
        [
          { ...cell, value: t('common.total'), fontWeight: 'bold', columnSpan: 2 },
          null,
          qty(sumBy((s) => Number(s.quantity ?? 0)), true),
          qty(sumBy((s) => Number(s.inOrders ?? 0)), true),
          qty(sumBy(rowTotal), true),
          { ...cell },
          { ...cell },
          sumCell(sumBy((s) => rowTotal(s) * Number(s.productPrice ?? 0)), true),
        ],
      ],
      {
        sheet: t('courierStock.title'),
        columns: [
          { width: 6 },
          { width: 36 },
          { width: 14 },
          { width: 14 },
          { width: 14 },
          { width: 10 },
          { width: 14 },
          { width: 16 },
        ],
      },
    ).toFile(`kuryer_zaxira_${name.replace(/[\\/:*?"<>|\s]+/g, '_')}_${today}.xlsx`)
  } catch (e) {
    error.value = apiError(e, 'errors.exportFailed')
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  try {
    await loadCouriersAndProducts()
  } catch (e) {
    error.value = apiError(e, 'errors.loadData')
  }
})
</script>

<template>
  <div>
    <PageHeader :title="t('courierStock.title')" :subtitle="t('courierStock.subtitle')">
      <template #actions>
        <AppButton variant="success" :loading="exporting" :disabled="!courierId" @click="exportExcel">
          <AppIcon v-if="!exporting" name="download" class="size-4.5" />
          {{ t('courierStock.exportExcel') }}
        </AppButton>
        <AppButton v-if="!readOnly" @click="openTransfer">
          <AppIcon name="send" class="size-4.5" />
          {{ t('courierStock.giveToCourier') }}
        </AppButton>
        <button
          v-if="!readOnly"
          type="button"
          class="inline-flex items-center justify-center gap-2 rounded-lg border border-warning-500 px-4 py-2.5 text-theme-sm font-medium text-warning-500 transition hover:bg-warning-500 hover:text-white disabled:cursor-not-allowed disabled:opacity-60 disabled:hover:bg-transparent disabled:hover:text-warning-500"
          :disabled="!courierId || !returnableStock.length"
          @click="openReturn"
        >
          <AppIcon name="undo" class="size-4.5" />
          {{ t('courierStock.returnToStore') }}
        </button>
      </template>
    </PageHeader>

    <div class="mb-4 rounded-2xl border border-gray-200 bg-white p-4 shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
      <div class="flex flex-wrap items-end gap-4">
        <AppSelect v-model="courierId" icon="user" :label="t('common.courier')" class="min-w-64 flex-1 sm:flex-none">
          <option value="">{{ t('common.select') }}</option>
          <option v-for="c in couriers" :key="c.id" :value="String(c.id)">{{ c.fullName }}</option>
        </AppSelect>
        <RouterLink
          v-if="!readOnly"
          to="/admin/courier-transfers"
          class="ml-auto inline-flex items-center gap-2 rounded-lg px-3 py-2.5 text-theme-sm font-medium text-brand-500 hover:bg-brand-50 dark:hover:bg-brand-500/10"
        >
          <AppIcon name="history" class="size-4.5" />
          {{ t('courierTransfers.title') }}
        </RouterLink>
      </div>
    </div>

    <div
      v-if="error"
      class="mb-4 flex items-center gap-2 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      <AppIcon name="alert" class="size-4.5" />
      {{ error }}
    </div>
    <div
      v-if="message"
      class="mb-4 flex items-center gap-2 rounded-xl border border-success-100 bg-success-50 px-4 py-3 text-theme-sm text-success-700 dark:border-success-500/20 dark:bg-success-500/10"
    >
      <AppIcon name="check" class="size-4.5" />
      {{ message }}
    </div>

    <div v-if="courierId" class="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-3">
      <StatCard
        :label="t('courierStock.productTypes')"
        :value="totals.types"
        :hint="t('courierStock.productTypesHint')"
        tone="purple"
        icon="layers"
      />
      <StatCard
        :label="t('courierStock.productCount')"
        :value="money(totals.qty)"
        :hint="t('courierStock.splitHint', { free: money(totals.free), orders: money(totals.inOrders) })"
        tone="brand"
        icon="orders"
      />
      <StatCard
        :label="t('courierStock.totalSum')"
        :value="money(totals.sum)"
        :hint="t('courierStock.splitHint', { free: money(totals.freeSum), orders: money(totals.inOrdersSum) })"
        tone="success"
        icon="cash"
      />
    </div>

    <h2 class="mb-3 flex items-center gap-2 text-lg font-semibold text-gray-800 dark:text-white/90">
      <AppIcon name="truck" class="text-brand-500" />
      {{ t('courierStock.currentStock') }}
      <span v-if="courierName" class="text-theme-sm font-normal text-gray-500 dark:text-gray-400">— {{ courierName }}</span>
    </h2>
    <DataTable
      :loading="loading"
      :empty="!loading && !stock.length ? t('courierStock.empty') : undefined"
    >
      <template #head>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.product') }}</th>
        <th class="px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('courierStock.onCourier') }}</th>
        <th class="px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('courierStock.inOrders') }}</th>
        <th class="px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.total') }}</th>
        <th class="px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.price') }}</th>
        <th class="px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.amount') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.unit') }}</th>
      </template>
      <tr v-for="s in stock" :key="s.id" :class="{ 'opacity-50': rowTotal(s) <= 0 }">
        <td class="px-5 py-3 text-theme-sm font-medium text-gray-800 dark:text-white/90">{{ s.productName || t('common.empty') }}</td>
        <td class="px-5 py-3 text-right text-theme-sm" :class="Number(s.quantity) > 0 ? 'font-semibold text-gray-800 dark:text-white/90' : 'text-gray-400'">
          {{ money(s.quantity) }}
        </td>
        <td class="px-5 py-3 text-right text-theme-sm">
          <span
            v-if="Number(s.inOrders) > 0"
            class="inline-flex items-center gap-1.5 whitespace-nowrap rounded-full bg-warning-50 px-2.5 py-0.5 text-theme-xs font-semibold text-warning-600 dark:bg-warning-500/15 dark:text-warning-500"
            :title="t('courierStock.inOrdersTitle', { count: s.inOrdersCount ?? 0 })"
          >
            <AppIcon name="receipt" class="size-3.5" />
            {{ money(s.inOrders) }}
            <span class="font-normal opacity-80">· {{ t('courierStock.ordersShort', { count: s.inOrdersCount ?? 0 }) }}</span>
          </span>
          <span v-else class="text-gray-400">0</span>
        </td>
        <td class="px-5 py-3 text-right text-theme-sm font-semibold text-gray-800 dark:text-white/90">{{ money(rowTotal(s)) }}</td>
        <td class="whitespace-nowrap px-5 py-3 text-right text-theme-sm text-gray-700 dark:text-gray-300">{{ money(s.productPrice) }}</td>
        <td class="whitespace-nowrap px-5 py-3 text-right text-theme-sm text-gray-700 dark:text-gray-300">
          {{ money(rowTotal(s) * Number(s.productPrice ?? 0)) }}
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ enumLabel('unitType', s.unitType, t('common.empty')) }}</td>
      </tr>
    </DataTable>

    <AppModal :open="transferOpen" size="lg" @close="transferOpen = false">
      <template #title>
        <span class="flex size-10 items-center justify-center rounded-xl bg-brand-50 text-brand-500 dark:bg-brand-500/15 dark:text-brand-400">
          <AppIcon name="send" />
        </span>
        <span>
          {{ t('courierStock.giveToCourier') }}
          <span v-if="transferCourierName" class="flex items-center gap-1 text-theme-xs font-normal text-gray-500 dark:text-gray-400">
            <AppIcon name="user" class="size-3.5" />{{ transferCourierName }}
          </span>
        </span>
      </template>

      <div
        v-if="transferError"
        class="mb-4 flex items-center gap-2 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
      >
        <AppIcon name="alert" class="size-4.5" />
        {{ transferError }}
      </div>

      <form class="space-y-4" @submit.prevent="doTransfer">
        <div class="grid grid-cols-1 gap-3 md:grid-cols-2">
          <AppSelect v-model="transferCourierId" icon="user" :label="t('common.courier')">
            <option value="">{{ t('common.select') }}</option>
            <option v-for="c in couriers" :key="c.id" :value="String(c.id)">{{ c.fullName }}</option>
          </AppSelect>
          <AppInput
            v-model="transferSearch"
            icon="box"
            :label="t('common.product')"
            :placeholder="t('common.search')"
            :disabled="!transferCourierId"
          />
        </div>

        <p v-if="!transferCourierId" class="rounded-xl border border-dashed border-gray-300 px-4 py-8 text-center text-theme-sm text-gray-500 dark:border-gray-700 dark:text-gray-400">
          {{ t('courierStock.needCourier') }}
        </p>
        <div v-else class="overflow-hidden rounded-xl border border-gray-200 dark:border-gray-800">
          <div class="flex items-center justify-between border-b border-gray-200 px-4 py-2.5 text-theme-sm text-gray-600 dark:border-gray-800 dark:text-gray-300">
            <span>{{ t('courierStock.pickProducts') }}</span>
            <span class="text-theme-xs text-gray-500">{{ t('courierStock.selectedItems', { count: transferItems.length }) }}</span>
          </div>
          <div class="max-h-[min(52vh,520px)] overflow-y-auto">
            <table class="min-w-full divide-y divide-gray-100 dark:divide-gray-800">
              <thead class="sticky top-0 bg-gray-50 dark:bg-gray-dark">
                <tr>
                  <th class="px-4 py-2.5 text-left text-theme-xs font-medium text-gray-500">{{ t('common.product') }}</th>
                  <th class="px-4 py-2.5 text-right text-theme-xs font-medium text-gray-500">{{ t('courierStock.inStore') }}</th>
                  <th class="px-4 py-2.5 text-right text-theme-xs font-medium text-gray-500">{{ t('courierStock.onCourier') }}</th>
                  <th class="px-4 py-2.5 text-right text-theme-xs font-medium text-gray-500">{{ t('common.quantity') }}</th>
                </tr>
              </thead>
              <tbody class="divide-y divide-gray-100 dark:divide-gray-800">
                <tr v-for="p in transferProducts" :key="p.id">
                  <td class="px-4 py-2.5 text-theme-sm font-medium text-gray-800 dark:text-white/90">
                    {{ p.name }}
                    <span class="ml-1 text-theme-xs font-normal text-gray-400">{{ enumLabel('unitType', p.unitType, '') }}</span>
                  </td>
                  <td class="px-4 py-2.5 text-right text-theme-sm text-gray-700 dark:text-gray-300">{{ money(p.storeQuantity) }}</td>
                  <td class="px-4 py-2.5 text-right text-theme-sm text-gray-700 dark:text-gray-300">{{ money(onCourierQty(p.id)) }}</td>
                  <td class="px-4 py-2.5">
                    <input
                      :value="transferQty[String(p.id)] || ''"
                      type="number"
                      min="0"
                      :max="Number(p.storeQuantity ?? 0)"
                      class="ml-auto block h-10 w-28 rounded-lg border border-gray-300 bg-transparent px-3 text-right text-theme-sm text-gray-800 shadow-theme-xs focus:border-brand-300 focus:outline-hidden focus:ring-3 focus:ring-brand-500/10 dark:border-gray-700 dark:text-white/90"
                      @input="setTransferQty(p.id, ($event.target as HTMLInputElement).value, Number(p.storeQuantity ?? 0))"
                    />
                  </td>
                </tr>
              </tbody>
            </table>
            <p v-if="!transferProducts.length" class="px-4 py-8 text-center text-theme-sm text-gray-500">{{ t('store.empty') }}</p>
          </div>
        </div>

        <div class="flex justify-end gap-2 border-t border-gray-100 pt-4 dark:border-gray-800">
          <AppButton type="button" variant="secondary" @click="transferOpen = false">
            <AppIcon name="x" class="size-4.5" />
            {{ t('common.cancel') }}
          </AppButton>
          <AppButton type="submit" :loading="transferSaving" :disabled="!transferCourierId || !transferItems.length || transferExceeds">
            <AppIcon v-if="!transferSaving" name="send" class="size-4.5" />
            {{ t('courierStock.give') }}
          </AppButton>
        </div>
      </form>
    </AppModal>

    <AppModal :open="returnOpen" @close="returnOpen = false">
      <template #title>
        <span class="flex size-10 items-center justify-center rounded-xl bg-warning-50 text-warning-500 dark:bg-warning-500/15">
          <AppIcon name="undo" />
        </span>
        <span>
          {{ t('courierStock.returnToStore') }}
          <span class="flex items-center gap-1 text-theme-xs font-normal text-gray-500 dark:text-gray-400">
            <AppIcon name="user" class="size-3.5" />{{ courierName }}
          </span>
        </span>
      </template>

      <div
        v-if="returnError"
        class="mb-4 flex items-center gap-2 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
      >
        <AppIcon name="alert" class="size-4.5" />
        {{ returnError }}
      </div>

      <form class="space-y-4" @submit.prevent="doReturn">
        <AppSelect v-model="returnForm.productId" icon="box" :label="t('courierStock.productFromStock')">
          <option value="">{{ t('common.select') }}</option>
          <option v-for="s in returnableStock" :key="s.id" :value="String(s.productId)">
            {{ s.productName }} ({{ money(s.quantity) }})
          </option>
        </AppSelect>

        <div class="space-y-1.5">
          <AppInput
            v-model="returnForm.quantity"
            icon="hash"
            type="number"
            :label="t('common.quantity')"
            :suffix="returnItem ? enumLabel('unitType', returnItem.unitType, '') : ''"
            :error="returnExceeds ? t('errors.insufficientStock') : undefined"
          />
          <div v-if="returnItem" class="flex items-center justify-between text-theme-xs text-gray-500 dark:text-gray-400">
            <span class="flex items-center gap-1">
              <AppIcon name="truck" class="size-3.5" />
              {{ t('courierStock.onCourier') }}: {{ money(returnItem.quantity) }}
            </span>
            <button
              type="button"
              class="font-medium text-warning-500 hover:underline"
              @click="returnForm.quantity = String(returnItem.quantity ?? '')"
            >
              {{ t('courierStock.returnAll') }}
            </button>
          </div>
        </div>

        <p
          v-if="returnItem && Number(returnForm.quantity) > 0 && !returnExceeds"
          class="flex items-center gap-2 rounded-xl bg-warning-50 px-3 py-2.5 text-theme-sm text-warning-600 dark:bg-warning-500/10 dark:text-warning-500"
        >
          <AppIcon name="arrow-down-left" class="size-4.5" />
          {{ t('courierStock.afterReturn', { qty: money(Number(returnItem.quantity ?? 0) - Number(returnForm.quantity)) }) }}
        </p>

        <div class="flex justify-end gap-2 border-t border-gray-100 pt-4 dark:border-gray-800">
          <AppButton type="button" variant="secondary" @click="returnOpen = false">
            <AppIcon name="x" class="size-4.5" />
            {{ t('common.cancel') }}
          </AppButton>
          <button
            type="submit"
            class="inline-flex items-center justify-center gap-2 rounded-lg bg-warning-500 px-4 py-2.5 text-theme-sm font-medium text-white transition hover:bg-warning-600 disabled:cursor-not-allowed disabled:opacity-60"
            :disabled="returnSaving || returnExceeds"
          >
            <span v-if="returnSaving" class="size-4 animate-spin rounded-full border-2 border-white/40 border-t-white" />
            <AppIcon v-else name="undo" class="size-4.5" />
            {{ t('courierStock.return') }}
          </button>
        </div>
      </form>
    </AppModal>
  </div>
</template>
