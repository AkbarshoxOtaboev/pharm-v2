<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/stores/auth.store'
import { enumLabel } from '@/i18n'
import { fetchOrder, fetchOrderComments, updateOrderStatus, type OrderDeliveredInfoResponse } from '@/api/orders.api'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import AppTextarea from '@/components/ui/AppTextarea.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import type { OrderDetailResponse, OrderStatus } from '@/types/api'
import { apiError, dateTime, fileUrl, money, statusTone } from '@/utils/format'
import { splitOrderItems } from '@/utils/orderItems'

const ORDER_STATUSES: OrderStatus[] = [
  'NEW',
  'CONFIRMED',
  'PROCESSING',
  'SHIPPED',
  'PENDING',
  'DELIVERED',
  'CANCELLED',
  'DELETED',
]

const LOCKED_STATUSES: OrderStatus[] = ['DELIVERED', 'CANCELLED', 'DELETED']

function isStatusLocked(status?: string | null) {
  return LOCKED_STATUSES.includes((status || '').toUpperCase() as OrderStatus)
}

const { t } = useI18n()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const orderId = computed(() => Number(route.params.id))
const readOnly = computed(() => auth.role === 'VIEWER')
const ordersPath = computed(() => (readOnly.value ? '/viewer/orders' : '/admin/orders'))

const detail = ref<OrderDetailResponse | null>(null)
const detailItemGroups = computed(() => splitOrderItems(detail.value?.items))
const notes = ref<OrderDeliveredInfoResponse[]>([])
const loading = ref(true)
const error = ref('')
const newStatus = ref('')
const statusComment = ref('')
const saving = ref(false)

async function load() {
  if (!orderId.value || Number.isNaN(orderId.value)) {
    error.value = t('errors.invalidOrderId')
    loading.value = false
    return
  }
  loading.value = true
  error.value = ''
  try {
    const [res, notesRes] = await Promise.all([
      fetchOrder(orderId.value),
      fetchOrderComments(orderId.value),
    ])
    detail.value = res.data
    notes.value = notesRes.data || []
    newStatus.value = res.data?.status || ''
    statusComment.value = ''
  } catch (e) {
    error.value = apiError(e, 'errors.loadOrder')
    notes.value = []
  } finally {
    loading.value = false
  }
}

async function saveStatus() {
  if (!detail.value?.orderId || !newStatus.value) return
  if (isStatusLocked(detail.value.status)) return
  if (newStatus.value === detail.value.status) return
  saving.value = true
  error.value = ''
  try {
    await updateOrderStatus(detail.value.orderId, newStatus.value, statusComment.value)
    statusComment.value = ''
    await load()
  } catch (e) {
    error.value = apiError(e, 'errors.updateStatus')
  } finally {
    saving.value = false
  }
}

watch(orderId, load)
onMounted(load)
</script>

<template>
  <div>
    <PageHeader
      :title="t('orders.titleNumber', { number: detail?.orderNumber || orderId })"
      :subtitle="t('orders.detailSubtitle')"
    >
      <template #actions>
        <AppButton variant="secondary" @click="router.push(ordersPath)">{{ t('common.back') }}</AppButton>
      </template>
    </PageHeader>

    <div
      v-if="error"
      class="mb-4 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      {{ error }}
    </div>

    <div v-if="loading" class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('common.loading') }}</div>

    <template v-else-if="detail">
      <div class="mb-4 rounded-2xl border border-gray-200 bg-white dark:border-gray-800 dark:bg-white/[0.03] p-5 shadow-theme-xs">
        <div class="mb-4 flex flex-wrap items-center gap-3">
          <AppBadge :tone="statusTone(detail.status)">{{ enumLabel('orderStatus', detail.status, t('common.empty')) }}</AppBadge>
          <span class="text-theme-sm text-gray-500 dark:text-gray-400">{{ detail.createdDate || '' }}</span>
        </div>
        <div class="grid grid-cols-1 gap-3 text-theme-sm text-gray-700 md:grid-cols-2 xl:grid-cols-3">
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.customer') }}:</span> {{ detail.fullName || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.phone') }}:</span> {{ detail.phone || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.amount') }}:</span> {{ money(detail.totalAmount) }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.address') }}:</span> {{ detail.address || t('common.empty') }}</p>
          <p>
            <span class="text-gray-500 dark:text-gray-400">{{ t('locations.place') }}:</span>
            {{ detail.districtName || t('common.empty') }}
          </p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.house') }}:</span> {{ detail.house || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.entrance') }}:</span> {{ detail.entrance || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.apartment') }}:</span> {{ detail.apartment || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.floor') }}:</span> {{ detail.floor || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.orientation') }}:</span> {{ detail.orientation || t('common.empty') }}</p>
          <p>
            <span class="text-gray-500 dark:text-gray-400">{{ t('common.courier') }}:</span>
            {{ detail.courier?.fullName || t('common.empty') }}
          </p>
        </div>

        <div v-if="!readOnly && !isStatusLocked(detail.status)" class="mt-5 space-y-3">
          <div class="flex flex-wrap items-end gap-2">
            <AppSelect v-model="newStatus" :label="t('orders.changeStatus')" class="min-w-56">
              <option v-for="s in ORDER_STATUSES" :key="s" :value="s">{{ enumLabel('orderStatus', s) }}</option>
            </AppSelect>
            <AppButton :loading="saving" @click="saveStatus">{{ t('common.update') }}</AppButton>
          </div>
          <AppTextarea
            v-model="statusComment"
            :label="t('orders.statusComment')"
            :placeholder="t('orders.statusCommentPlaceholder')"
            :maxlength="200"
            :rows="2"
          />
        </div>
      </div>

      <h2 class="mb-3 text-lg font-semibold text-gray-800 dark:text-white/90">{{ t('orders.products') }}</h2>
      <DataTable
        :loading="false"
        :empty="!(detail.items && detail.items.length) ? t('orders.noProducts') : undefined"
      >
        <template #head>
          <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.product') }}</th>
          <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.quantity') }}</th>
          <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.price') }}</th>
          <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.amount') }}</th>
          <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.bonus') }}</th>
        </template>
        <tr v-if="detailItemGroups.paid.length && detailItemGroups.bonus.length">
          <td colspan="5" class="bg-gray-50 px-5 py-2 text-theme-xs font-semibold uppercase tracking-wide text-gray-500 dark:bg-white/[0.03] dark:text-gray-400">
            {{ t('orders.paidProducts') }}
          </td>
        </tr>
        <tr v-for="(item, i) in detailItemGroups.paid" :key="`paid-${item.id ?? i}`">
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
            {{ item.productName || item.productId }}
          </td>
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ item.quantity ?? 0 }}</td>
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ money(item.price) }}</td>
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ money(item.totalSum) }}</td>
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
            <AppBadge tone="gray">{{ t('common.no') }}</AppBadge>
          </td>
        </tr>
        <tr v-if="detailItemGroups.bonus.length">
          <td colspan="5" class="bg-success-50 px-5 py-2 text-theme-xs font-semibold uppercase tracking-wide text-success-700 dark:bg-success-500/10 dark:text-success-400">
            {{ t('orders.bonusProducts') }}
          </td>
        </tr>
        <tr
          v-for="(item, i) in detailItemGroups.bonus"
          :key="`bonus-${item.id ?? i}`"
          class="bg-success-50/70 dark:bg-success-500/10"
        >
          <td class="px-5 py-3 text-theme-sm text-gray-800 dark:text-white/90">
            <div class="flex flex-wrap items-center gap-2">
              <span>{{ item.productName || item.productId }}</span>
              <AppBadge tone="success">{{ t('common.bonus') }}</AppBadge>
            </div>
          </td>
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ item.quantity ?? 0 }}</td>
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ money(item.price) }}</td>
          <td class="px-5 py-3 text-theme-sm font-medium text-success-700 dark:text-success-400">{{ money(item.totalSum) }}</td>
          <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
            <AppBadge tone="success">{{ t('common.yes') }}</AppBadge>
          </td>
        </tr>
      </DataTable>

      <h2 class="mb-3 mt-6 text-lg font-semibold text-gray-800 dark:text-white/90">{{ t('orders.deliveryNotes') }}</h2>
      <div v-if="!notes.length" class="text-theme-sm text-gray-500 dark:text-gray-400">
        {{ t('orders.noDeliveryNotes') }}
      </div>
      <div v-else class="space-y-3">
        <div
          v-for="(note, idx) in notes"
          :key="idx"
          class="rounded-2xl border border-gray-200 bg-white p-5 shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]"
        >
          <p class="text-theme-xs text-gray-400">{{ note.createdAt ? dateTime(note.createdAt) : t('common.empty') }}</p>
          <p class="mt-2 text-theme-sm text-gray-800 dark:text-gray-200">
            {{ note.comment || t('common.empty') }}
          </p>
          <a
            v-if="fileUrl(note.image)"
            :href="fileUrl(note.image)"
            target="_blank"
            rel="noopener"
            class="mt-3 block"
          >
            <img
              :src="fileUrl(note.image)"
              :alt="t('common.photo')"
              class="max-h-96 w-full rounded-lg object-contain bg-gray-50 dark:bg-white/[0.03]"
            />
          </a>
        </div>
      </div>
    </template>
  </div>
</template>
