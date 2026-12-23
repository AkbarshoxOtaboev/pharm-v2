<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { enumLabel } from '@/i18n'
import {
  approveInventorySession,
  cancelInventorySession,
  fetchInventorySession,
  saveInventoryCounts,
  saveInventoryRecount,
  submitInventorySession,
} from '@/api/inventory.api'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppInput from '@/components/ui/AppInput.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import StatCard from '@/components/ui/StatCard.vue'
import type { InventoryLineResponse, InventorySessionResponse } from '@/types/api'
import { apiError, dateTime, isoDate, statusTone } from '@/utils/format'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const session = ref<InventorySessionResponse | null>(null)
const loading = ref(false)
const saving = ref(false)
const exporting = ref(false)
const error = ref('')
const search = ref('')
const location = ref('')
const drafts = reactive<Record<number, { quantity: string; reason: string }>>({})

const id = computed(() => Number(route.params.id))
const counting = computed(() => session.value?.status === 'COUNTING')
const review = computed(() => session.value?.status === 'REVIEW')
const closed = computed(() => session.value?.status === 'APPROVED' || session.value?.status === 'CANCELLED')

const lines = computed(() => {
  const q = search.value.trim().toLowerCase()
  return (session.value?.lines || []).filter((line) => {
    if (location.value && line.location !== location.value) return false
    if (!q) return true
    return `${line.productName || ''} ${line.courierName || ''}`.toLowerCase().includes(q)
  })
})

function fillDrafts(data: InventorySessionResponse) {
  for (const key of Object.keys(drafts)) delete drafts[Number(key)]
  for (const line of data.lines || []) {
    const qty = data.status === 'REVIEW' || data.status === 'APPROVED'
      ? (line.recountQty ?? line.countedQty)
      : line.countedQty
    drafts[line.id] = {
      quantity: qty == null ? '' : String(qty),
      reason: line.reason || '',
    }
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await fetchInventorySession(id.value)
    session.value = res.data
    if (res.data) fillDrafts(res.data)
  } catch (e) {
    error.value = apiError(e)
  } finally {
    loading.value = false
  }
}

function payload(onlyFilled: boolean) {
  return (session.value?.lines || [])
    .map((line) => {
      const draft = drafts[line.id]
      const quantity = String(draft?.quantity ?? '').trim()
      if (!quantity) return null
      return {
        lineId: line.id,
        quantity: Number(quantity),
        reason: String(draft?.reason ?? '').trim() || undefined,
      }
    })
    .filter((item): item is { lineId: number; quantity: number; reason?: string } => {
      if (!item) return false
      if (!onlyFilled) return true
      return Number.isFinite(item.quantity)
    })
}

async function saveCounts() {
  const items = payload(true)
  if (!items.length) return
  saving.value = true
  error.value = ''
  try {
    const res = await saveInventoryCounts(id.value, items)
    session.value = res.data
    if (res.data) fillDrafts(res.data)
  } catch (e) {
    error.value = apiError(e)
  } finally {
    saving.value = false
  }
}

async function submit() {
  saving.value = true
  error.value = ''
  try {
    const items = payload(true)
    if (items.length) await saveInventoryCounts(id.value, items)
    const res = await submitInventorySession(id.value)
    session.value = res.data
    if (res.data) fillDrafts(res.data)
  } catch (e) {
    error.value = apiError(e)
  } finally {
    saving.value = false
  }
}

async function saveRecount() {
  const items = payload(true)
  if (!items.length) return
  saving.value = true
  error.value = ''
  try {
    const res = await saveInventoryRecount(id.value, items)
    session.value = res.data
    if (res.data) fillDrafts(res.data)
  } catch (e) {
    error.value = apiError(e)
  } finally {
    saving.value = false
  }
}

async function approve() {
  if (!window.confirm(t('inventory.confirmApprove'))) return
  saving.value = true
  error.value = ''
  try {
    const items = payload(true)
    if (items.length) await saveInventoryRecount(id.value, items)
    const res = await approveInventorySession(id.value)
    session.value = res.data
    if (res.data) fillDrafts(res.data)
  } catch (e) {
    error.value = apiError(e)
  } finally {
    saving.value = false
  }
}

async function cancel() {
  if (!window.confirm(t('inventory.confirmCancel'))) return
  saving.value = true
  error.value = ''
  try {
    const res = await cancelInventorySession(id.value)
    session.value = res.data
    if (res.data) fillDrafts(res.data)
  } catch (e) {
    error.value = apiError(e)
  } finally {
    saving.value = false
  }
}

function qty(line: InventoryLineResponse, value?: number | null) {
  if (value == null) return t('common.empty')
  return String(value)
}

async function exportExcel() {
  if (!session.value) return
  exporting.value = true
  error.value = ''
  try {
    const { default: writeXlsxFile } = await import('write-excel-file/browser')
    const rows = session.value.lines || []
    const today = isoDate(new Date())
    const header = (value: string) => ({
      value,
      fontWeight: 'bold' as const,
      backgroundColor: '#E5E7EB',
      borderStyle: 'thin' as const,
      align: 'center' as const,
    })
    const cell = { borderStyle: 'thin' as const }
    const num = (value: number | null | undefined) => ({
      ...cell,
      value: value == null ? '' : Number(value),
      type: value == null ? String : Number,
      align: 'center' as const,
    })
    await writeXlsxFile(
      [
        [{ value: t('inventory.excelTitle'), fontWeight: 'bold', fontSize: 14, columnSpan: 10 }, null, null, null, null, null, null, null, null, null],
        [{ value: `#${session.value.id} · ${today}`, columnSpan: 10 }, null, null, null, null, null, null, null, null, null],
        [],
        [
          header('№'),
          header(t('inventory.location')),
          header(t('common.courier')),
          header(t('common.product')),
          header(t('inventory.systemQty')),
          header(t('inventory.reservedQty')),
          header(t('inventory.countQty')),
          header(t('inventory.recountQty')),
          header(t('inventory.variance')),
          header(t('inventory.reason')),
        ],
        ...rows.map((r, i) => [
          { ...cell, value: i + 1, type: Number, align: 'center' as const },
          { ...cell, value: enumLabel('inventoryLocation', r.location) },
          { ...cell, value: r.courierName || '' },
          { ...cell, value: r.productName || '' },
          num(session.value?.blind ? null : r.systemQty),
          num(session.value?.blind ? null : r.reservedQty),
          num(r.countedQty),
          num(session.value?.blind ? null : r.recountQty),
          num(session.value?.blind ? null : r.variance),
          { ...cell, value: r.reason || '' },
        ]),
      ],
      {
        sheet: t('inventory.title'),
        columns: [
          { width: 6 }, { width: 12 }, { width: 20 }, { width: 32 }, { width: 12 },
          { width: 12 }, { width: 12 }, { width: 12 }, { width: 12 }, { width: 24 },
        ],
      },
    ).toFile(`inventarizatsiya_${session.value.id}_${today}.xlsx`)
  } catch (e) {
    error.value = apiError(e, 'errors.exportFailed')
  } finally {
    exporting.value = false
  }
}

watch(id, load)
onMounted(load)
</script>

<template>
  <div>
    <PageHeader
      :title="session ? `${t('inventory.detailTitle')} #${session.id}` : t('inventory.detailTitle')"
      :subtitle="session ? enumLabel('inventoryScope', session.scope) : ''"
    >
      <template #actions>
        <AppButton variant="secondary" @click="router.push('/admin/inventory')">{{ t('common.back') }}</AppButton>
        <AppButton variant="success" :loading="exporting" :disabled="!session" @click="exportExcel">
          {{ t('inventory.exportExcel') }}
        </AppButton>
      </template>
    </PageHeader>

    <div
      v-if="error"
      class="mb-4 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      {{ error }}
    </div>

    <div v-if="session" class="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <StatCard :label="t('common.status')" :value="enumLabel('inventoryStatus', session.status)" />
      <StatCard :label="t('inventory.progress')" :value="`${session.countedCount}/${session.lineCount}`" />
      <StatCard :label="t('inventory.shortage')" :value="session.blind ? '—' : String(session.shortageQty ?? 0)" />
      <StatCard :label="t('inventory.surplus')" :value="session.blind ? '—' : String(session.surplusQty ?? 0)" />
    </div>

    <div v-if="session" class="mb-4 flex flex-wrap items-center gap-3 text-theme-sm text-gray-500 dark:text-gray-400">
      <AppBadge :tone="statusTone(session.status)">{{ enumLabel('inventoryStatus', session.status) }}</AppBadge>
      <span v-if="session.courierName">{{ session.courierName }}</span>
      <span>{{ t('inventory.snapshotAt') }}: {{ dateTime(session.snapshotAt) }}</span>
      <span v-if="session.createdByName">{{ t('inventory.createdBy') }}: {{ session.createdByName }}</span>
    </div>

    <p v-if="counting" class="mb-4 text-theme-sm text-gray-500 dark:text-gray-400">{{ t('inventory.blindHint') }}</p>
    <p v-else-if="review" class="mb-4 text-theme-sm text-gray-500 dark:text-gray-400">{{ t('inventory.reviewHint') }}</p>

    <div class="mb-4 grid grid-cols-1 gap-3 md:grid-cols-3">
      <AppInput v-model="search" :label="t('inventory.search')" />
      <AppSelect v-model="location" :label="t('inventory.location')">
        <option value="">{{ t('inventory.allLocations') }}</option>
        <option value="WAREHOUSE">{{ enumLabel('inventoryLocation', 'WAREHOUSE') }}</option>
        <option value="COURIER">{{ enumLabel('inventoryLocation', 'COURIER') }}</option>
      </AppSelect>
    </div>

    <DataTable :loading="loading" :empty="!loading && !lines.length ? t('common.empty') : undefined">
      <template #head>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.location') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.courier') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.product') }}</th>
        <th v-if="!counting" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.systemQty') }}</th>
        <th v-if="!counting" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.reservedQty') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.countQty') }}</th>
        <th v-if="!counting" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.recountQty') }}</th>
        <th v-if="!counting" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.variance') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.reason') }}</th>
      </template>
      <tr v-for="line in lines" :key="line.id" :class="line.mismatch ? 'bg-warning-50/60 dark:bg-warning-500/10' : ''">
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ enumLabel('inventoryLocation', line.location) }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ line.courierName || t('common.empty') }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ line.productName }}</td>
        <td v-if="!counting" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ qty(line, line.systemQty) }}</td>
        <td v-if="!counting" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ qty(line, line.reservedQty) }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <input
            v-if="counting && drafts[line.id]"
            v-model="drafts[line.id].quantity"
            type="number"
            min="0"
            step="0.01"
            class="h-10 w-28 rounded-lg border border-gray-300 bg-transparent px-3 text-theme-sm dark:border-gray-700"
          />
          <span v-else>{{ qty(line, line.countedQty) }}</span>
        </td>
        <td v-if="!counting" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <input
            v-if="review && drafts[line.id]"
            v-model="drafts[line.id].quantity"
            type="number"
            min="0"
            step="0.01"
            class="h-10 w-28 rounded-lg border border-gray-300 bg-transparent px-3 text-theme-sm dark:border-gray-700"
          />
          <span v-else>{{ qty(line, line.recountQty) }}</span>
        </td>
        <td v-if="!counting" class="px-5 py-3 text-theme-sm" :class="line.mismatch ? 'text-warning-600' : 'text-gray-700 dark:text-gray-300'">
          {{ qty(line, line.variance) }}
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <input
            v-if="!closed && drafts[line.id]"
            v-model="drafts[line.id].reason"
            type="text"
            class="h-10 w-40 rounded-lg border border-gray-300 bg-transparent px-3 text-theme-sm dark:border-gray-700"
          />
          <span v-else>{{ line.reason || t('common.empty') }}</span>
        </td>
      </tr>
    </DataTable>

    <div v-if="session && !closed" class="mt-4 flex flex-wrap justify-end gap-2">
      <AppButton variant="danger" :loading="saving" @click="cancel">{{ t('inventory.cancelSession') }}</AppButton>
      <AppButton v-if="counting" variant="secondary" :loading="saving" @click="saveCounts">{{ t('inventory.saveCounts') }}</AppButton>
      <AppButton v-if="counting" :loading="saving" @click="submit">{{ t('inventory.submit') }}</AppButton>
      <AppButton v-if="review" variant="secondary" :loading="saving" @click="saveRecount">{{ t('inventory.saveRecount') }}</AppButton>
      <AppButton v-if="review" variant="success" :loading="saving" @click="approve">{{ t('inventory.approve') }}</AppButton>
    </div>
  </div>
</template>
