<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { fetchCashSummary } from '@/api/cashRegister.api'
import { fetchCourierStats } from '@/api/orders.api'
import { fetchCouriers } from '@/api/users.api'
import AppButton from '@/components/ui/AppButton.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import AppInput from '@/components/ui/AppInput.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import StatCard from '@/components/ui/StatCard.vue'
import UserAvatar from '@/components/ui/UserAvatar.vue'
import type { CashSummaryResponse, CourierStatsResponse, UserResponse } from '@/types/api'
import { apiError, dateTime, isoDate, money } from '@/utils/format'

const REFRESH_MS = 30_000

type PeriodKey = 'day' | 'month' | 'year'
const PERIODS: PeriodKey[] = ['day', 'month', 'year']

interface PeriodSnap {
  stats: CourierStatsResponse | null
  handedSum: number
  handedCount: number
}

const { t } = useI18n()

const monthStart = () => {
  const now = new Date()
  return isoDate(new Date(now.getFullYear(), now.getMonth(), 1))
}

const couriers = ref<UserResponse[]>([])
const courierId = ref('')
// Default range = the current month (1st day … today).
const fromDate = ref(monthStart())
const toDate = ref(isoDate(new Date()))
const stats = ref<CourierStatsResponse | null>(null)
const cash = ref<CashSummaryResponse | null>(null)
const loading = ref(false)
const error = ref('')
const updatedAt = ref<Date | null>(null)

const emptySnap = (): PeriodSnap => ({ stats: null, handedSum: 0, handedCount: 0 })
const snaps = reactive<Record<PeriodKey, PeriodSnap>>({
  day: emptySnap(),
  month: emptySnap(),
  year: emptySnap(),
})

const isCurrentMonth = computed(() => fromDate.value === monthStart() && toDate.value === isoDate(new Date()))
const isLive = computed(() => !toDate.value || toDate.value >= isoDate(new Date()))
const updatedLabel = computed(() =>
  updatedAt.value
    ? updatedAt.value.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
    : '',
)
const courier = computed(() => couriers.value.find((c) => String(c.id) === courierId.value))
const courierCash = computed(() => cash.value?.couriers?.[0])
const periodLabel = computed(() => `${dateTime(fromDate.value) || '…'} — ${dateTime(toDate.value) || '…'}`)

/* ---- hero: how much of the collected money is already handed to the cash register ---- */
const onCourierSum = computed(() => Number(courierCash.value?.onCourierSum ?? 0))
const handedSum = computed(() => Number(courierCash.value?.handedSum ?? 0))
const handedPercent = computed(() => {
  const total = onCourierSum.value + handedSum.value
  return total > 0 ? Math.round((handedSum.value / total) * 100) : 0
})

/* ---- payment split (selected range) ---- */
const cashSum = computed(() => Number(stats.value?.cashTotal ?? 0))
const cardSum = computed(() => Number(stats.value?.cardTotal ?? 0))
const cashPercent = computed(() => {
  const total = cashSum.value + cardSum.value
  return total > 0 ? Math.round((cashSum.value / total) * 100) : 0
})
const cardPercent = computed(() => (cashSum.value + cardSum.value > 0 ? 100 - cashPercent.value : 0))

/* ---- day / month / year snapshots ---- */
function periodRange(key: PeriodKey) {
  const now = new Date()
  const y = now.getFullYear()
  const m = now.getMonth()
  if (key === 'day') {
    const d = isoDate(now)
    return { from: d, to: d }
  }
  if (key === 'month') {
    return { from: isoDate(new Date(y, m, 1)), to: isoDate(new Date(y, m + 1, 0)) }
  }
  return { from: isoDate(new Date(y, 0, 1)), to: isoDate(new Date(y, 11, 31)) }
}

function periodTitle(key: PeriodKey) {
  const now = new Date()
  if (key === 'day') return dateTime(isoDate(now))
  if (key === 'month') return `${t(`months.${now.getMonth()}`)} ${now.getFullYear()}`
  return `${now.getFullYear()}`
}

const slideTone: Record<PeriodKey, string> = {
  day: 'from-[#0ba5ec] to-[#0086c9] shadow-[0_10px_24px_rgba(11,165,236,0.25)]',
  month: 'from-[#465fff] to-[#3641f5] shadow-[0_10px_24px_rgba(70,95,255,0.25)]',
  year: 'from-[#7A5AF8] to-[#6941C6] shadow-[0_10px_24px_rgba(122,90,248,0.25)]',
}

function tiles(key: PeriodKey) {
  const s = snaps[key]
  return [
    { label: t('courierReports.cashTotal'), value: money(s.stats?.cashTotal), dot: 'bg-brand-500', sub: '' },
    { label: t('courierReports.cardTotal'), value: money(s.stats?.cardTotal), dot: 'bg-cyan-500', sub: '' },
    { label: t('courierReports.cancelledSum'), value: money(s.stats?.cancelledSum), dot: 'bg-error-500', sub: '' },
    {
      label: t('courierReports.handedToCash'),
      value: money(s.handedSum),
      sub: t('cash.ordersHint', { count: s.handedCount }),
      dot: 'bg-success-500',
    },
  ]
}

async function fetchSnaps(id: number): Promise<Record<PeriodKey, PeriodSnap>> {
  const entries = await Promise.all(
    PERIODS.map(async (key) => {
      const r = periodRange(key)
      const [statsRes, cashRes] = await Promise.all([
        fetchCourierStats(id, r),
        fetchCashSummary({ courierId: id, ...r }),
      ])
      const row = cashRes.data?.couriers?.[0]
      const snap: PeriodSnap = {
        stats: statsRes.data,
        handedSum: Number(row?.handedSum ?? 0),
        handedCount: Number(row?.handedCount ?? 0),
      }
      return [key, snap] as const
    }),
  )
  return Object.fromEntries(entries) as Record<PeriodKey, PeriodSnap>
}

/* ---- swipeable carousel (CSS scroll-snap: touch swipe + mouse drag + tabs/arrows) ---- */
const track = ref<HTMLElement | null>(null)
const activeIdx = ref(0)
const dragging = ref(false)
let dragStartX = 0
let dragStartLeft = 0
let dragDelta = 0

function onTrackScroll() {
  const el = track.value
  if (!el || !el.clientWidth) return
  activeIdx.value = Math.min(PERIODS.length - 1, Math.max(0, Math.round(el.scrollLeft / el.clientWidth)))
}

function goTo(i: number) {
  const el = track.value
  if (!el) return
  const idx = Math.min(PERIODS.length - 1, Math.max(0, i))
  activeIdx.value = idx
  el.scrollTo({ left: idx * el.clientWidth, behavior: 'smooth' })
}

function onPointerDown(e: PointerEvent) {
  const el = track.value
  if (e.pointerType !== 'mouse' || !el) return
  dragging.value = true
  dragStartX = e.clientX
  dragStartLeft = el.scrollLeft
  dragDelta = 0
  el.setPointerCapture(e.pointerId)
}

function onPointerMove(e: PointerEvent) {
  const el = track.value
  if (!dragging.value || !el) return
  dragDelta = e.clientX - dragStartX
  el.scrollLeft = dragStartLeft - dragDelta
}

async function onPointerUp(e: PointerEvent) {
  const el = track.value
  if (!dragging.value || !el) return
  dragging.value = false
  if (el.hasPointerCapture(e.pointerId)) el.releasePointerCapture(e.pointerId)
  const base = Math.round(dragStartLeft / el.clientWidth)
  const target = dragDelta < -60 ? base + 1 : dragDelta > 60 ? base - 1 : base
  await nextTick()
  goTo(target)
}

function onTrackKey(e: KeyboardEvent) {
  if (e.key === 'ArrowLeft') goTo(activeIdx.value - 1)
  else if (e.key === 'ArrowRight') goTo(activeIdx.value + 1)
}

/* ---- loading ---- */
async function loadCouriers() {
  const res = await fetchCouriers()
  couriers.value = res.data || []
  if (!courierId.value && couriers.value.length) {
    courierId.value = String(couriers.value[0].id)
  }
}

let loadSeq = 0
async function loadReport(silent = false) {
  if (!courierId.value) {
    stats.value = null
    cash.value = null
    for (const key of PERIODS) snaps[key] = emptySnap()
    return
  }
  if (fromDate.value && toDate.value && fromDate.value > toDate.value) {
    error.value = t('errors.dateRangeInvalid')
    return
  }
  const seq = ++loadSeq
  if (!silent) loading.value = true
  error.value = ''
  try {
    const id = Number(courierId.value)
    const from = fromDate.value || undefined
    const to = toDate.value || undefined
    const [statsRes, cashRes, snapRes] = await Promise.all([
      fetchCourierStats(id, { from, to }),
      fetchCashSummary({ courierId: id, from, to }),
      fetchSnaps(id),
    ])
    if (seq !== loadSeq) return
    stats.value = statsRes.data
    cash.value = cashRes.data
    for (const key of PERIODS) snaps[key] = snapRes[key]
    updatedAt.value = new Date()
  } catch (e) {
    if (seq === loadSeq) error.value = apiError(e, 'errors.loadCourierReport')
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

let followCurrentMonth = true
watch([courierId, fromDate, toDate], () => {
  followCurrentMonth = isCurrentMonth.value
  void loadReport()
})

function resetToCurrentMonth() {
  fromDate.value = monthStart()
  toDate.value = isoDate(new Date())
}

let timer: ReturnType<typeof setInterval> | undefined
function tick() {
  if (document.hidden) return
  if (followCurrentMonth && !isCurrentMonth.value) {
    resetToCurrentMonth()
    return
  }
  if (isLive.value) void loadReport(true)
}

onMounted(async () => {
  timer = setInterval(tick, REFRESH_MS)
  try {
    await loadCouriers()
  } catch (e) {
    error.value = apiError(e, 'errors.loadData')
  }
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<template>
  <div>
    <PageHeader :title="t('courierReports.title')" :subtitle="t('courierReports.subtitle')">
      <template #actions>
        <RouterLink
          to="/admin/accepted-payments"
          class="inline-flex items-center gap-2 rounded-lg border border-gray-200 bg-white px-4 py-2.5 text-theme-sm font-medium text-gray-700 hover:bg-gray-50 dark:border-gray-800 dark:bg-white/5 dark:text-gray-300 dark:hover:bg-white/10"
        >
          <AppIcon name="check" class="size-4.5" />
          {{ t('nav.acceptedPayments') }}
        </RouterLink>
        <RouterLink
          to="/admin/cash-register"
          class="inline-flex items-center gap-2 rounded-lg border border-gray-200 bg-white px-4 py-2.5 text-theme-sm font-medium text-gray-700 hover:bg-gray-50 dark:border-gray-800 dark:bg-white/5 dark:text-gray-300 dark:hover:bg-white/10"
        >
          <AppIcon name="cash" class="size-4.5" />
          {{ t('nav.cash') }}
        </RouterLink>
      </template>
    </PageHeader>

    <div
      v-if="error"
      class="mb-4 flex items-center gap-2 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      <AppIcon name="alert" class="size-4.5" />
      {{ error }}
    </div>

    <!-- Filters -->
    <div class="mb-6 rounded-2xl border border-gray-200 bg-white p-4 shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
      <div class="flex flex-wrap items-end gap-3">
        <AppSelect v-model="courierId" icon="user" :label="t('common.courier')" class="min-w-56">
          <option value="">{{ t('common.select') }}</option>
          <option v-for="c in couriers" :key="c.id" :value="String(c.id)">{{ c.fullName }}</option>
        </AppSelect>
        <AppInput v-model="fromDate" icon="calendar" :label="t('common.from')" type="date" />
        <AppInput v-model="toDate" icon="calendar" :label="t('common.to')" type="date" />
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

    <div
      v-if="!courierId"
      class="rounded-2xl border border-gray-200 bg-white px-5 py-8 text-center text-theme-sm text-gray-500 dark:border-gray-800 dark:bg-white/[0.03] dark:text-gray-400"
    >
      {{ t('courierReports.selectCourier') }}
    </div>

    <template v-else>
      <!-- Hero: courier + cash status -->
      <div class="relative mb-6 overflow-hidden rounded-3xl bg-gradient-to-br from-[#101828] via-[#1d2939] to-[#344054] p-5 text-white shadow-lg md:p-7">
        <div class="absolute -top-10 -right-10 size-40 rounded-full bg-white/5" />
        <div class="absolute -bottom-14 left-1/3 size-48 rounded-full bg-white/5" />
        <div class="relative flex flex-col gap-6 lg:flex-row lg:items-center lg:justify-between">
          <div class="flex items-center gap-4">
            <UserAvatar :avatar="courier?.avatar" :name="courier?.fullName" size="lg" />
            <div class="min-w-0">
              <p class="truncate text-xl font-semibold md:text-2xl">{{ courier?.fullName || t('common.empty') }}</p>
              <p v-if="courier?.personalPhone || courier?.workPhone" class="mt-0.5 flex items-center gap-1.5 text-theme-sm text-white/70">
                <AppIcon name="phone" class="size-4" />
                {{ courier?.personalPhone || courier?.workPhone }}
              </p>
              <p class="mt-1 inline-flex items-center gap-1.5 rounded-full bg-white/10 px-2.5 py-0.5 text-theme-xs text-white/80">
                <AppIcon name="calendar" class="size-3.5" />
                {{ periodLabel }}
              </p>
            </div>
          </div>

          <div class="grid flex-1 grid-cols-2 gap-3 lg:max-w-xl">
            <div class="rounded-2xl bg-white/10 p-4 backdrop-blur-sm">
              <p class="flex items-center gap-1.5 text-theme-xs text-white/70">
                <span class="size-2 rounded-full bg-warning-500" />
                {{ t('cash.onCourier') }}
              </p>
              <p class="mt-1.5 truncate text-xl font-bold md:text-2xl">{{ money(courierCash?.onCourierSum) }}</p>
              <p class="mt-0.5 text-theme-xs text-white/60">
                {{
                  courierCash?.onCourierCount
                    ? t('courierReports.onCourierHint', {
                        count: courierCash.onCourierCount,
                        date: dateTime(courierCash.oldestOnCourierAt),
                      })
                    : t('courierReports.noDebt')
                }}
              </p>
            </div>
            <div class="rounded-2xl bg-white/10 p-4 backdrop-blur-sm">
              <p class="flex items-center gap-1.5 text-theme-xs text-white/70">
                <span class="size-2 rounded-full bg-success-500" />
                {{ t('cash.handedInPeriod') }}
              </p>
              <p class="mt-1.5 truncate text-xl font-bold md:text-2xl">{{ money(courierCash?.handedSum) }}</p>
              <p class="mt-0.5 text-theme-xs text-white/60">
                {{
                  courierCash?.lastHandedAt
                    ? t('courierReports.handedHint', {
                        count: courierCash.handedCount,
                        date: dateTime(courierCash.lastHandedAt),
                      })
                    : t('cash.ordersHint', { count: courierCash?.handedCount ?? 0 })
                }}
              </p>
            </div>
            <div class="col-span-2">
              <div class="mb-1.5 flex items-center justify-between text-theme-xs text-white/70">
                <span>{{ t('courierReports.handoverProgress') }}</span>
                <span class="font-semibold text-white">{{ handedPercent }}%</span>
              </div>
              <div class="h-2.5 overflow-hidden rounded-full bg-white/15">
                <div
                  class="h-full rounded-full bg-gradient-to-r from-success-500 to-[#6ce9a6] transition-all duration-500"
                  :style="{ width: `${handedPercent}%` }"
                />
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Swipeable day / month / year -->
      <div class="mb-6 overflow-hidden rounded-3xl border border-gray-200 bg-white shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
        <div class="flex flex-wrap items-center justify-between gap-3 px-5 pt-5 sm:px-6">
          <div>
            <h2 class="text-lg font-semibold text-gray-800 dark:text-white/90">{{ t('courierReports.periodsTitle') }}</h2>
            <p class="text-theme-xs text-gray-500 dark:text-gray-400">{{ t('courierReports.swipeHint') }}</p>
          </div>
          <div class="flex items-center gap-2">
            <div class="inline-flex rounded-xl bg-gray-100 p-1 dark:bg-white/5">
              <button
                v-for="(key, i) in PERIODS"
                :key="key"
                type="button"
                class="rounded-lg px-3.5 py-1.5 text-theme-sm font-medium transition"
                :class="
                  activeIdx === i
                    ? 'bg-white text-gray-900 shadow-theme-xs dark:bg-gray-800 dark:text-white'
                    : 'text-gray-500 hover:text-gray-700 dark:text-gray-400 dark:hover:text-gray-200'
                "
                @click="goTo(i)"
              >
                {{ t(`courierReports.period.${key}`) }}
              </button>
            </div>
            <div class="hidden gap-1 sm:flex">
              <button
                type="button"
                class="flex size-9 items-center justify-center rounded-lg border border-gray-200 text-gray-600 transition hover:bg-gray-50 disabled:opacity-40 dark:border-gray-800 dark:text-gray-300 dark:hover:bg-white/5"
                :disabled="activeIdx <= 0"
                :aria-label="t('common.previous')"
                @click="goTo(activeIdx - 1)"
              >
                <AppIcon name="chevron-left" class="size-4.5" />
              </button>
              <button
                type="button"
                class="flex size-9 items-center justify-center rounded-lg border border-gray-200 text-gray-600 transition hover:bg-gray-50 disabled:opacity-40 dark:border-gray-800 dark:text-gray-300 dark:hover:bg-white/5"
                :disabled="activeIdx >= PERIODS.length - 1"
                :aria-label="t('common.next')"
                @click="goTo(activeIdx + 1)"
              >
                <AppIcon name="chevron-right" class="size-4.5" />
              </button>
            </div>
          </div>
        </div>

        <div
          ref="track"
          tabindex="0"
          class="mt-4 flex touch-pan-x overflow-x-auto outline-none [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
          :class="dragging ? 'cursor-grabbing snap-none select-none' : 'cursor-grab snap-x snap-mandatory scroll-smooth'"
          @scroll.passive="onTrackScroll"
          @pointerdown="onPointerDown"
          @pointermove="onPointerMove"
          @pointerup="onPointerUp"
          @pointercancel="onPointerUp"
          @keydown="onTrackKey"
        >
          <div v-for="key in PERIODS" :key="key" class="w-full shrink-0 snap-center px-5 pb-2 sm:px-6">
            <div class="grid grid-cols-1 gap-4 lg:grid-cols-5">
              <div
                class="relative overflow-hidden rounded-2xl bg-gradient-to-br p-5 text-white lg:col-span-2"
                :class="slideTone[key]"
              >
                <div class="absolute -top-6 -right-6 size-28 rounded-full bg-white/10" />
                <div class="absolute -bottom-8 -left-4 size-24 rounded-full bg-white/10" />
                <div class="relative">
                  <p class="text-theme-sm font-medium text-white/80">{{ t(`courierReports.period.${key}`) }}</p>
                  <p class="text-theme-xs text-white/70">{{ periodTitle(key) }}</p>
                  <p class="mt-4 truncate text-3xl font-bold tracking-tight">{{ money(snaps[key].stats?.totalSum) }}</p>
                  <p class="mt-1 text-theme-xs text-white/70">{{ t('courierReports.deliveredOnly') }}</p>
                  <div class="mt-4 flex flex-wrap items-center gap-x-4 gap-y-1 text-theme-sm">
                    <span class="inline-flex items-center gap-1.5">
                      <AppIcon name="check" class="size-4" />
                      {{ snaps[key].stats?.deliveredCount ?? 0 }} {{ t('courierReports.deliveredCount').toLowerCase() }}
                    </span>
                    <span class="inline-flex items-center gap-1.5 text-white/80">
                      <AppIcon name="receipt" class="size-4" />
                      {{ snaps[key].stats?.totalOrders ?? 0 }} {{ t('courierReports.totalOrders').toLowerCase() }}
                    </span>
                  </div>
                </div>
              </div>

              <div class="grid grid-cols-2 gap-3 lg:col-span-3">
                <div
                  v-for="tile in tiles(key)"
                  :key="tile.label"
                  class="rounded-2xl border border-gray-100 bg-gray-50/70 p-4 dark:border-gray-800 dark:bg-white/[0.03]"
                >
                  <p class="flex items-center gap-2 text-theme-xs text-gray-500 dark:text-gray-400">
                    <span class="size-2 rounded-full" :class="tile.dot" />
                    {{ tile.label }}
                  </p>
                  <p class="mt-2 truncate text-lg font-semibold text-gray-800 md:text-xl dark:text-white/90">{{ tile.value }}</p>
                  <p v-if="tile.sub" class="mt-0.5 text-theme-xs text-gray-400">{{ tile.sub }}</p>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="flex justify-center gap-2 pb-4 pt-3">
          <button
            v-for="(key, i) in PERIODS"
            :key="key"
            type="button"
            class="h-2 rounded-full transition-all"
            :class="activeIdx === i ? 'w-6 bg-brand-500' : 'w-2 bg-gray-300 dark:bg-gray-700'"
            :aria-label="t(`courierReports.period.${key}`)"
            @click="goTo(i)"
          />
        </div>
      </div>

      <!-- Selected range -->
      <div class="mb-3 flex flex-wrap items-center justify-between gap-2">
        <h2 class="text-lg font-semibold text-gray-800 dark:text-white/90">{{ t('courierReports.rangeTitle') }}</h2>
        <span class="inline-flex items-center gap-1.5 rounded-full bg-gray-100 px-3 py-1 text-theme-xs text-gray-600 dark:bg-white/5 dark:text-gray-400">
          <AppIcon name="calendar" class="size-3.5" />
          {{ periodLabel }}
        </span>
      </div>

      <div class="mb-4 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3">
        <StatCard
          :label="t('courierReports.totalSum')"
          :value="money(stats?.totalSum)"
          :hint="t('courierReports.deliveredOnly')"
          tone="success"
          icon="monthly"
        />
        <StatCard :label="t('courierReports.cashTotal')" :value="money(stats?.cashTotal)" tone="brand" icon="cash" />
        <StatCard :label="t('courierReports.cardTotal')" :value="money(stats?.cardTotal)" tone="cyan" icon="monthly" />
      </div>

      <div class="mb-6 rounded-2xl border border-gray-200 bg-white p-5 shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
        <div class="mb-3 flex items-center justify-between">
          <h3 class="text-theme-sm font-semibold text-gray-800 dark:text-white/90">{{ t('courierReports.paymentSplit') }}</h3>
          <span class="text-theme-xs text-gray-500 dark:text-gray-400">{{ t('courierReports.byPaymentType') }}</span>
        </div>
        <div class="flex h-3 overflow-hidden rounded-full bg-gray-100 dark:bg-white/5">
          <div class="h-full bg-brand-500 transition-all duration-500" :style="{ width: `${cashPercent}%` }" />
          <div class="h-full bg-cyan-500 transition-all duration-500" :style="{ width: `${cardPercent}%` }" />
        </div>
        <div class="mt-3 flex flex-wrap items-center gap-x-6 gap-y-1 text-theme-sm text-gray-600 dark:text-gray-400">
          <span class="inline-flex items-center gap-2">
            <span class="size-2.5 rounded-full bg-brand-500" />
            {{ t('courierReports.cashTotal') }} · <b class="text-gray-800 dark:text-white/90">{{ cashPercent }}%</b>
          </span>
          <span class="inline-flex items-center gap-2">
            <span class="size-2.5 rounded-full bg-cyan-500" />
            {{ t('courierReports.cardTotal') }} · <b class="text-gray-800 dark:text-white/90">{{ cardPercent }}%</b>
          </span>
        </div>
      </div>

      <div class="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard :label="t('courierReports.totalOrders')" :value="stats?.totalOrders ?? 0" tone="purple" icon="orders" />
        <StatCard :label="t('courierReports.deliveredCount')" :value="stats?.deliveredCount ?? 0" tone="success" icon="delivered" />
        <StatCard :label="t('courierReports.cancelledCount')" :value="stats?.canceledCount ?? 0" tone="error" icon="cancelled" />
        <StatCard :label="t('courierReports.pendingCount')" :value="stats?.pendingCount ?? 0" tone="warning" icon="daily" />
      </div>

      <p v-if="loading" class="mt-4 text-center text-theme-xs text-gray-400">{{ t('common.loading') }}</p>
    </template>
  </div>
</template>
