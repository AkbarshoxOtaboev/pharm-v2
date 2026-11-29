<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { intlLocale, type AppLocale } from '@/i18n'
import { dateTime, isoDate } from '@/utils/format'
import AppIcon from './AppIcon.vue'

/**
 * Swipeable Kunlik / Oylik / Yillik period picker.
 * - swipe (touch / mouse drag), tabs or dots switch the granularity,
 * - the arrows move the period back and forth,
 * - v-model:from / v-model:to hold the resulting ISO range; a range that does not match
 *   any period (typed by hand) is shown as "custom".
 */
type PeriodKey = 'day' | 'month' | 'year'
const PERIODS: PeriodKey[] = ['day', 'month', 'year']

const props = defineProps<{ from?: string; to?: string }>()
const emit = defineEmits<{ 'update:from': [value: string]; 'update:to': [value: string] }>()

const { t, locale } = useI18n()

const today = () => isoDate(new Date())

function parseIso(iso: string) {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d)
}

function startOf(mode: PeriodKey, anchor: string) {
  const d = parseIso(anchor)
  if (mode === 'day') return anchor
  if (mode === 'month') return isoDate(new Date(d.getFullYear(), d.getMonth(), 1))
  return isoDate(new Date(d.getFullYear(), 0, 1))
}

/** Range of the period containing `anchor`; "to" never goes past today. */
function rangeOf(mode: PeriodKey, anchor: string) {
  const d = parseIso(anchor)
  const from = startOf(mode, anchor)
  let to = anchor
  if (mode === 'month') to = isoDate(new Date(d.getFullYear(), d.getMonth() + 1, 0))
  if (mode === 'year') to = isoDate(new Date(d.getFullYear(), 11, 31))
  const now = today()
  return { from, to: mode !== 'day' && to > now ? now : to }
}

function shift(mode: PeriodKey, anchor: string, dir: 1 | -1) {
  const d = parseIso(anchor)
  if (mode === 'day') return isoDate(new Date(d.getFullYear(), d.getMonth(), d.getDate() + dir))
  if (mode === 'month') return isoDate(new Date(d.getFullYear(), d.getMonth() + dir, 1))
  return isoDate(new Date(d.getFullYear() + dir, 0, 1))
}

const mode = ref<PeriodKey>('month')
const anchor = ref(today())
const custom = ref(false)

const activeIdx = computed(() => PERIODS.indexOf(mode.value))

/** Finds a period that exactly matches the given range (so presets / typed ranges stay in sync). */
function detect(from?: string, to?: string): { mode: PeriodKey; anchor: string } | null {
  if (!from || !to) return null
  // Prefer the current mode so an ambiguous range (e.g. the 1st of a month) does not switch it.
  const order = [mode.value, ...(['month', 'year', 'day'] as PeriodKey[]).filter((m) => m !== mode.value)]
  for (const m of order) {
    const r = rangeOf(m, from)
    if (r.from === from && r.to === to) return { mode: m, anchor: from }
  }
  return null
}

watch(
  () => [props.from, props.to] as const,
  ([from, to]) => {
    const found = detect(from, to)
    if (found) {
      custom.value = false
      mode.value = found.mode
      anchor.value = found.anchor
    } else {
      custom.value = true
      if (from) anchor.value = from
    }
  },
  { immediate: true },
)

function apply(m: PeriodKey, a: string) {
  mode.value = m
  anchor.value = a
  custom.value = false
  const r = rangeOf(m, a)
  emit('update:from', r.from)
  emit('update:to', r.to)
}

function label(key: PeriodKey) {
  const a = parseIso(anchor.value)
  if (key === 'day') return dateTime(anchor.value)
  if (key === 'year') return String(a.getFullYear())
  const name = a.toLocaleDateString(intlLocale(locale.value as AppLocale), { month: 'long', year: 'numeric' })
  return name.charAt(0).toUpperCase() + name.slice(1)
}

function subLabel(key: PeriodKey) {
  const r = rangeOf(key, anchor.value)
  return r.from === r.to ? dateTime(r.from) : `${dateTime(r.from)} — ${dateTime(r.to)}`
}

function canNext(key: PeriodKey) {
  return startOf(key, shift(key, anchor.value, 1)) <= today()
}

const isCurrent = computed(() => {
  const now = today()
  return startOf(mode.value, anchor.value) === startOf(mode.value, now)
})

function step(key: PeriodKey, dir: 1 | -1) {
  if (dir === 1 && !canNext(key)) return
  apply(key, shift(key, anchor.value, dir))
}

function goCurrent() {
  apply(mode.value, today())
}

/* ---- carousel (CSS scroll-snap: touch swipe + mouse drag + tabs/dots) ---- */
const track = ref<HTMLElement | null>(null)
const dragging = ref(false)
let programmatic = false
let programmaticTimer: ReturnType<typeof setTimeout> | undefined
let dragStartX = 0
let dragStartLeft = 0
let dragDelta = 0

function scrollToIdx(idx: number, smooth = true) {
  const el = track.value
  if (!el) return
  programmatic = true
  clearTimeout(programmaticTimer)
  el.scrollTo({ left: idx * el.clientWidth, behavior: smooth ? 'smooth' : 'auto' })
  programmaticTimer = setTimeout(() => {
    programmatic = false
  }, 500)
}

function selectMode(key: PeriodKey) {
  if (key === mode.value && !custom.value) return
  scrollToIdx(PERIODS.indexOf(key))
  apply(key, anchor.value)
}

function onTrackScroll() {
  const el = track.value
  if (!el || !el.clientWidth || programmatic) return
  const idx = Math.min(PERIODS.length - 1, Math.max(0, Math.round(el.scrollLeft / el.clientWidth)))
  if (idx !== activeIdx.value) apply(PERIODS[idx], anchor.value)
}

function onPointerDown(e: PointerEvent) {
  const el = track.value
  if (e.pointerType !== 'mouse' || !el) return
  if ((e.target as HTMLElement).closest('button')) return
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
  const target = Math.min(PERIODS.length - 1, Math.max(0, dragDelta < -60 ? base + 1 : dragDelta > 60 ? base - 1 : base))
  await nextTick()
  scrollToIdx(target)
  if (target !== activeIdx.value) apply(PERIODS[target], anchor.value)
}

function onKey(e: KeyboardEvent) {
  const idx = activeIdx.value + (e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0)
  if (idx === activeIdx.value || idx < 0 || idx >= PERIODS.length) return
  selectMode(PERIODS[idx])
}

// When the mode changes from outside (preset buttons, typed range matching a period) follow it with the track.
watch(mode, async (m) => {
  await nextTick()
  const el = track.value
  if (!el) return
  const idx = PERIODS.indexOf(m)
  if (Math.round(el.scrollLeft / (el.clientWidth || 1)) !== idx) scrollToIdx(idx, el.clientWidth > 0)
})

// Initial position (no animation) once the track is mounted.
watch(
  track,
  async (el) => {
    if (!el) return
    await nextTick()
    scrollToIdx(activeIdx.value, false)
  },
  { once: true },
)

onBeforeUnmount(() => clearTimeout(programmaticTimer))
</script>

<template>
  <div class="overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
    <div class="flex flex-wrap items-center justify-between gap-3 px-4 pt-4 sm:px-5">
      <div class="inline-flex rounded-xl bg-gray-100 p-1 dark:bg-white/5">
        <button
          v-for="key in PERIODS"
          :key="key"
          type="button"
          class="rounded-lg px-3.5 py-1.5 text-theme-sm font-medium transition"
          :class="
            mode === key && !custom
              ? 'bg-white text-gray-900 shadow-theme-xs dark:bg-gray-800 dark:text-white'
              : 'text-gray-500 hover:text-gray-700 dark:text-gray-400 dark:hover:text-gray-200'
          "
          @click="selectMode(key)"
        >
          {{ t(`periodSwiper.${key}`) }}
        </button>
      </div>
      <div class="flex items-center gap-2 text-theme-xs">
        <span
          v-if="custom"
          class="inline-flex items-center gap-1.5 rounded-full bg-warning-50 px-2.5 py-1 font-medium text-warning-600 dark:bg-warning-500/15 dark:text-warning-500"
        >
          <AppIcon name="pencil" class="size-3.5" />
          {{ t('periodSwiper.custom') }}
        </span>
        <button
          v-else-if="!isCurrent"
          type="button"
          class="rounded-full bg-brand-50 px-3 py-1 font-medium text-brand-600 transition hover:bg-brand-100 dark:bg-brand-500/15 dark:text-brand-400"
          @click="goCurrent"
        >
          {{ t('periodSwiper.current') }}
        </button>
        <span class="hidden text-gray-400 sm:inline">{{ t('periodSwiper.hint') }}</span>
      </div>
    </div>

    <div
      ref="track"
      tabindex="0"
      class="mt-2 flex touch-pan-x overflow-x-auto outline-none [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
      :class="dragging ? 'cursor-grabbing snap-none select-none' : 'cursor-grab snap-x snap-mandatory scroll-smooth'"
      @scroll.passive="onTrackScroll"
      @pointerdown="onPointerDown"
      @pointermove="onPointerMove"
      @pointerup="onPointerUp"
      @pointercancel="onPointerUp"
      @keydown="onKey"
    >
      <div v-for="key in PERIODS" :key="key" class="w-full shrink-0 snap-center px-4 py-3 sm:px-5">
        <div class="flex items-center justify-between gap-3 rounded-xl bg-gray-50 px-2 py-2 dark:bg-white/[0.03]">
          <button
            type="button"
            class="flex size-10 shrink-0 items-center justify-center rounded-lg border border-gray-200 bg-white text-gray-600 transition hover:bg-gray-50 dark:border-gray-800 dark:bg-white/5 dark:text-gray-300 dark:hover:bg-white/10"
            :aria-label="t('common.previous')"
            @click="step(key, -1)"
          >
            <AppIcon name="chevron-left" class="size-5" />
          </button>
          <div class="min-w-0 text-center">
            <p class="truncate text-lg font-semibold text-gray-800 dark:text-white/90">{{ label(key) }}</p>
            <p class="text-theme-xs text-gray-500 dark:text-gray-400">{{ subLabel(key) }}</p>
          </div>
          <button
            type="button"
            class="flex size-10 shrink-0 items-center justify-center rounded-lg border border-gray-200 bg-white text-gray-600 transition hover:bg-gray-50 disabled:cursor-not-allowed disabled:opacity-40 dark:border-gray-800 dark:bg-white/5 dark:text-gray-300 dark:hover:bg-white/10"
            :disabled="!canNext(key)"
            :aria-label="t('common.next')"
            @click="step(key, 1)"
          >
            <AppIcon name="chevron-right" class="size-5" />
          </button>
        </div>
      </div>
    </div>

    <div class="flex justify-center gap-2 pb-3">
      <button
        v-for="(key, i) in PERIODS"
        :key="key"
        type="button"
        class="h-2 rounded-full transition-all"
        :class="activeIdx === i && !custom ? 'w-6 bg-brand-500' : 'w-2 bg-gray-300 dark:bg-gray-700'"
        :aria-label="t(`periodSwiper.${key}`)"
        @click="selectMode(key)"
      />
    </div>
  </div>
</template>
