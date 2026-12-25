<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { enumLabel } from '@/i18n'
import { downloadAuditLogsExcel, fetchAuditLog, fetchAuditLogs, fetchAuditRetention } from '@/api/auditLogs.api'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppInput from '@/components/ui/AppInput.vue'
import AppModal from '@/components/ui/AppModal.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import PaginationBar from '@/components/ui/PaginationBar.vue'
import type { AuditLogResponse } from '@/types/api'
import { apiError, dateTime, isoDate } from '@/utils/format'

const METHODS = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE']
const ACTIONS = ['LOGIN', 'LOGOUT', 'REFRESH', 'READ', 'CREATE', 'UPDATE', 'DELETE', 'STATUS_CHANGE', 'EXPORT', 'OTHER']
const PAGE_SIZES = [50, 100, 200]

const { t } = useI18n()
const rows = ref<AuditLogResponse[]>([])
const loading = ref(false)
const error = ref('')
const page = ref(0)
const size = ref('50')
const totalPages = ref(0)
const totalElements = ref(0)

const monthStart = () => {
  const now = new Date()
  return isoDate(new Date(now.getFullYear(), now.getMonth(), 1))
}
const username = ref('')
const httpMethod = ref('')
const endpoint = ref('')
const ipAddress = ref('')
const action = ref('')
const success = ref('')
const fromDate = ref(monthStart())
const toDate = ref(isoDate(new Date()))

const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<AuditLogResponse | null>(null)
const exporting = ref(false)
const retentionDays = ref(90)

const isCurrentMonth = computed(
  () => fromDate.value === monthStart() && toDate.value === isoDate(new Date()),
)

let loadSeq = 0
async function load() {
  if (fromDate.value && toDate.value && fromDate.value > toDate.value) {
    error.value = t('errors.dateRangeInvalid')
    rows.value = []
    totalElements.value = 0
    totalPages.value = 0
    return
  }
  const seq = ++loadSeq
  loading.value = true
  error.value = ''
  try {
    const res = await fetchAuditLogs({
      username: username.value.trim() || undefined,
      httpMethod: httpMethod.value || undefined,
      endpoint: endpoint.value.trim() || undefined,
      ipAddress: ipAddress.value.trim() || undefined,
      action: action.value || undefined,
      success: success.value === '' ? undefined : success.value === 'true',
      fromDate: fromDate.value || undefined,
      toDate: toDate.value || undefined,
      page: page.value,
      size: Number(size.value),
    })
    if (seq !== loadSeq) return
    rows.value = res.data || []
    totalPages.value = res.meta?.totalPages ?? 1
    totalElements.value = res.meta?.totalElements ?? rows.value.length
  } catch (e) {
    if (seq === loadSeq) error.value = apiError(e, 'errors.loadAuditLogs')
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

watch([username, httpMethod, endpoint, ipAddress, action, success, fromDate, toDate, size], () => {
  page.value = 0
  void load()
})

function goToPage(p: number) {
  page.value = p
  void load()
}

function resetFilters() {
  username.value = ''
  httpMethod.value = ''
  endpoint.value = ''
  ipAddress.value = ''
  action.value = ''
  success.value = ''
  fromDate.value = monthStart()
  toDate.value = isoDate(new Date())
}

function methodTone(method?: string) {
  if (method === 'GET') return 'brand'
  if (method === 'POST') return 'success'
  if (method === 'DELETE') return 'error'
  if (method === 'PUT' || method === 'PATCH') return 'warning'
  return 'gray'
}

async function openDetail(row: AuditLogResponse) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = row
  try {
    const res = await fetchAuditLog(row.id)
    detail.value = res.data
  } catch (e) {
    error.value = apiError(e, 'errors.loadAuditLogs')
  } finally {
    detailLoading.value = false
  }
}

function prettyBody(value?: string) {
  if (!value) return t('common.empty')
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}

async function exportExcel() {
  exporting.value = true
  error.value = ''
  try {
    await downloadAuditLogsExcel({
      username: username.value.trim() || undefined,
      httpMethod: httpMethod.value || undefined,
      endpoint: endpoint.value.trim() || undefined,
      ipAddress: ipAddress.value.trim() || undefined,
      action: action.value || undefined,
      success: success.value === '' ? undefined : success.value === 'true',
      fromDate: fromDate.value || undefined,
      toDate: toDate.value || undefined,
    })
  } catch (e) {
    error.value = apiError(e, 'errors.exportFailed')
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  try {
    const res = await fetchAuditRetention()
    if (res.data?.retentionDays) retentionDays.value = res.data.retentionDays
  } catch {
    /* default 90 */
  }
  await load()
})
</script>

<template>
  <div>
    <PageHeader :title="t('auditLogs.title')" :subtitle="t('auditLogs.subtitle', { days: retentionDays })">
      <template #actions>
        <AppButton variant="success" :loading="exporting" @click="exportExcel">
          {{ t('auditLogs.exportExcel') }}
        </AppButton>
      </template>
    </PageHeader>

    <div class="mb-4 rounded-2xl border border-gray-200 bg-white p-4 shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
      <div class="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-4">
        <AppInput v-model="username" :label="t('auditLogs.user')" :placeholder="t('auditLogs.userPlaceholder')" />
        <AppSelect v-model="httpMethod" :label="t('auditLogs.method')">
          <option value="">{{ t('common.all') }}</option>
          <option v-for="m in METHODS" :key="m" :value="m">{{ m }}</option>
        </AppSelect>
        <AppInput v-model="endpoint" :label="t('auditLogs.endpoint')" placeholder="/api/v1/orders" />
        <AppInput v-model="ipAddress" :label="t('auditLogs.ip')" placeholder="127.0.0.1" />
        <AppSelect v-model="action" :label="t('auditLogs.action')">
          <option value="">{{ t('common.all') }}</option>
          <option v-for="a in ACTIONS" :key="a" :value="a">{{ enumLabel('auditAction', a) }}</option>
        </AppSelect>
        <AppSelect v-model="success" :label="t('auditLogs.result')">
          <option value="">{{ t('common.all') }}</option>
          <option value="true">{{ t('auditLogs.success') }}</option>
          <option value="false">{{ t('auditLogs.failed') }}</option>
        </AppSelect>
        <AppInput v-model="fromDate" :label="t('common.from')" type="date" />
        <AppInput v-model="toDate" :label="t('common.to')" type="date" />
      </div>
      <div class="mt-3 flex flex-wrap items-end gap-3">
        <AppSelect v-model="size" :label="t('common.limit')" class="w-32">
          <option v-for="s in PAGE_SIZES" :key="s" :value="String(s)">{{ s }}</option>
        </AppSelect>
        <AppButton v-if="!isCurrentMonth || username || httpMethod || endpoint || ipAddress || action || success" variant="secondary" @click="resetFilters">
          {{ t('common.clear') }}
        </AppButton>
      </div>
    </div>

    <div
      v-if="error"
      class="mb-4 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      {{ error }}
    </div>

    <DataTable :loading="loading" :empty="!loading && !rows.length ? t('auditLogs.empty') : undefined">
      <template #head>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.createdAt') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('auditLogs.user') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.role') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('auditLogs.action') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('auditLogs.method') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('auditLogs.endpoint') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('auditLogs.ip') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.status') }}</th>
        <th class="px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('auditLogs.duration') }}</th>
      </template>
      <tr
        v-for="row in rows"
        :key="row.id"
        class="cursor-pointer hover:bg-gray-50 dark:hover:bg-white/[0.03]"
        @click="openDetail(row)"
      >
        <td class="whitespace-nowrap px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ dateTime(row.createdAt) || t('common.empty') }}
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <div class="flex flex-col leading-snug">
            <span class="font-medium text-gray-800 dark:text-white/90">{{ row.fullName || row.username || t('auditLogs.anonymous') }}</span>
            <span v-if="row.username" class="text-theme-xs text-gray-500 dark:text-gray-400">{{ row.username }}</span>
          </div>
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ row.role ? enumLabel('role', row.role) : t('common.empty') }}
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ enumLabel('auditAction', row.action, t('common.empty')) }}
        </td>
        <td class="px-5 py-3">
          <AppBadge :tone="methodTone(row.httpMethod)">{{ row.httpMethod || t('common.empty') }}</AppBadge>
        </td>
        <td class="max-w-72 px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <p class="truncate" :title="row.endpoint">{{ row.endpoint || t('common.empty') }}</p>
        </td>
        <td class="whitespace-nowrap px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ row.ipAddress || t('common.empty') }}
        </td>
        <td class="px-5 py-3">
          <AppBadge :tone="row.success ? 'success' : 'error'">
            {{ row.statusCode ?? t('common.empty') }}
          </AppBadge>
        </td>
        <td class="whitespace-nowrap px-5 py-3 text-right text-theme-sm text-gray-700 dark:text-gray-300">
          {{ row.durationMs != null ? `${row.durationMs} ms` : t('common.empty') }}
        </td>
      </tr>
    </DataTable>

    <PaginationBar
      :page="page"
      :total-pages="totalPages"
      :total-elements="totalElements"
      :loading="loading"
      @update:page="goToPage"
    />

    <AppModal :open="detailOpen" :title="t('auditLogs.detail')" size="lg" @close="detailOpen = false">
      <div v-if="detailLoading" class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('common.loading') }}</div>
      <div v-else-if="detail" class="space-y-4">
        <div class="grid grid-cols-1 gap-3 text-theme-sm text-gray-700 md:grid-cols-2 dark:text-gray-300">
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.user') }}:</span> {{ detail.fullName || detail.username || t('auditLogs.anonymous') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.login') }}:</span> {{ detail.username || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.role') }}:</span> {{ detail.role ? enumLabel('role', detail.role) : t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.action') }}:</span> {{ enumLabel('auditAction', detail.action) }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.method') }}:</span> {{ detail.httpMethod || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.status') }}:</span> {{ detail.statusCode ?? t('common.empty') }}</p>
          <p class="md:col-span-2"><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.endpoint') }}:</span> {{ detail.endpoint || t('common.empty') }}</p>
          <p class="md:col-span-2"><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.query') }}:</span> {{ detail.queryString || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.ip') }}:</span> {{ detail.ipAddress || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.duration') }}:</span> {{ detail.durationMs != null ? `${detail.durationMs} ms` : t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.sessionId') }}:</span> {{ detail.sessionId || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.deviceId') }}:</span> {{ detail.deviceId || t('common.empty') }}</p>
          <p class="md:col-span-2"><span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.userAgent') }}:</span> {{ detail.userAgent || t('common.empty') }}</p>
          <p v-if="detail.errorMessage" class="md:col-span-2 text-error-600">
            <span class="text-gray-500 dark:text-gray-400">{{ t('auditLogs.error') }}:</span> {{ detail.errorMessage }}
          </p>
        </div>
        <div>
          <p class="mb-2 text-theme-sm font-medium text-gray-700 dark:text-gray-300">{{ t('auditLogs.requestBody') }}</p>
          <pre class="max-h-72 overflow-auto rounded-xl bg-gray-50 p-4 text-theme-xs text-gray-800 dark:bg-white/[0.03] dark:text-gray-200">{{ prettyBody(detail.requestBody) }}</pre>
        </div>
        <div>
          <p class="mb-2 text-theme-sm font-medium text-gray-700 dark:text-gray-300">{{ t('auditLogs.oldValue') }}</p>
          <pre class="max-h-72 overflow-auto rounded-xl bg-gray-50 p-4 text-theme-xs text-gray-800 dark:bg-white/[0.03] dark:text-gray-200">{{ prettyBody(detail.oldValue) }}</pre>
        </div>
        <div>
          <p class="mb-2 text-theme-sm font-medium text-gray-700 dark:text-gray-300">{{ t('auditLogs.newValue') }}</p>
          <pre class="max-h-72 overflow-auto rounded-xl bg-gray-50 p-4 text-theme-xs text-gray-800 dark:bg-white/[0.03] dark:text-gray-200">{{ prettyBody(detail.newValue) }}</pre>
        </div>
      </div>
    </AppModal>
  </div>
</template>
