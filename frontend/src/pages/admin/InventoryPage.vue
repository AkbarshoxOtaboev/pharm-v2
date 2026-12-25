<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { enumLabel } from '@/i18n'
import { createInventorySession, fetchInventorySessions } from '@/api/inventory.api'
import { fetchCouriers } from '@/api/users.api'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import AppTextarea from '@/components/ui/AppTextarea.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import type { InventorySessionResponse, UserResponse } from '@/types/api'
import { apiError, dateTime, statusTone } from '@/utils/format'

const { t } = useI18n()
const router = useRouter()
const items = ref<InventorySessionResponse[]>([])
const couriers = ref<UserResponse[]>([])
const loading = ref(false)
const error = ref('')
const createOpen = ref(false)
const saving = ref(false)
const createError = ref('')
const form = reactive({
  scope: 'WAREHOUSE',
  courierId: '',
  comment: '',
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [sessions, courierRes] = await Promise.all([
      fetchInventorySessions(),
      fetchCouriers().catch(() => ({ data: [] as UserResponse[] })),
    ])
    items.value = sessions.data || []
    couriers.value = courierRes.data || []
  } catch (e) {
    error.value = apiError(e)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.scope = 'WAREHOUSE'
  form.courierId = ''
  form.comment = ''
  createError.value = ''
  createOpen.value = true
}

async function save() {
  if (form.scope === 'COURIER' && !form.courierId) {
    createError.value = t('inventory.needCourier')
    return
  }
  saving.value = true
  createError.value = ''
  try {
    const res = await createInventorySession({
      scope: form.scope,
      courierId: form.scope === 'COURIER' ? Number(form.courierId) : undefined,
      comment: form.comment.trim() || undefined,
    })
    createOpen.value = false
    if (res.data?.id) {
      await router.push(`/admin/inventory/${res.data.id}`)
      return
    }
    await load()
  } catch (e) {
    createError.value = apiError(e)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader :title="t('inventory.title')" :subtitle="t('inventory.subtitle')">
      <template #actions>
        <AppButton @click="openCreate">{{ t('inventory.create') }}</AppButton>
      </template>
    </PageHeader>

    <div
      v-if="error"
      class="mb-4 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      {{ error }}
    </div>

    <p class="mb-4 text-theme-sm text-gray-500 dark:text-gray-400">{{ t('inventory.freezeHint') }}</p>

    <DataTable :loading="loading" :empty="!loading && !items.length ? t('inventory.empty') : undefined">
      <template #head>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.id') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.scope') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.courier') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.status') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.progress') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.mismatch') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.startedAt') }}</th>
        <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('inventory.finishedAt') }}</th>
      </template>
      <tr
        v-for="row in items"
        :key="row.id"
        class="cursor-pointer hover:bg-gray-50 dark:hover:bg-white/5"
        @click="router.push(`/admin/inventory/${row.id}`)"
      >
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">#{{ row.id }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ enumLabel('inventoryScope', row.scope) }}
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ row.courierName || t('common.empty') }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <AppBadge :tone="statusTone(row.status)">{{ enumLabel('inventoryStatus', row.status) }}</AppBadge>
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ row.countedCount }}/{{ row.lineCount }}
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ row.status === 'COUNTING' ? t('common.empty') : row.mismatchCount }}
        </td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ dateTime(row.snapshotAt || row.createdAt) }}</td>
        <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          {{ row.approvedAt || row.cancelledAt ? dateTime(row.approvedAt || row.cancelledAt) : t('common.empty') }}
        </td>
      </tr>
    </DataTable>

    <AppModal :open="createOpen" :title="t('inventory.createTitle')" @close="createOpen = false">
      <div
        v-if="createError"
        class="mb-3 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
      >
        {{ createError }}
      </div>
      <form class="space-y-3" @submit.prevent="save">
        <AppSelect v-model="form.scope" :label="t('inventory.scope')">
          <option value="WAREHOUSE">{{ enumLabel('inventoryScope', 'WAREHOUSE') }}</option>
          <option value="COURIER">{{ enumLabel('inventoryScope', 'COURIER') }}</option>
          <option value="FULL">{{ enumLabel('inventoryScope', 'FULL') }}</option>
        </AppSelect>
        <AppSelect v-if="form.scope === 'COURIER'" v-model="form.courierId" :label="t('common.courier')">
          <option value="">{{ t('common.select') }}</option>
          <option v-for="c in couriers" :key="c.id" :value="String(c.id)">{{ c.fullName }}</option>
        </AppSelect>
        <AppTextarea v-model="form.comment" :label="t('common.comment')" />
        <p class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('inventory.freezeHint') }}</p>
        <div class="flex justify-end gap-2">
          <AppButton type="button" variant="secondary" @click="createOpen = false">{{ t('common.cancel') }}</AppButton>
          <AppButton type="submit" :loading="saving">{{ t('inventory.open') }}</AppButton>
        </div>
      </form>
    </AppModal>
  </div>
</template>
