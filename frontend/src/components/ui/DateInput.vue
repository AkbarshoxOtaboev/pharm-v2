<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import AppIcon from './AppIcon.vue'

/**
 * Date field that can be typed by hand as dd.mm.yyyy (auto-formatted while typing)
 * and also picked from the native calendar. v-model is an ISO date (yyyy-mm-dd) or ''.
 */
const props = defineProps<{
  modelValue?: string
  label?: string
  icon?: string
  placeholder?: string
}>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

function toText(iso?: string) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso ?? '')
  return m ? `${m[3]}.${m[2]}.${m[1]}` : ''
}

function parse(text: string): string | null {
  const m = /^(\d{2})\.(\d{2})\.(\d{4})$/.exec(text)
  if (!m) return null
  const day = Number(m[1])
  const month = Number(m[2])
  const year = Number(m[3])
  if (year < 1900 || year > 2100) return null
  const d = new Date(year, month - 1, day)
  if (d.getFullYear() !== year || d.getMonth() !== month - 1 || d.getDate() !== day) return null
  return `${m[3]}-${m[2]}-${m[1]}`
}

const text = ref(toText(props.modelValue))
const picker = ref<HTMLInputElement | null>(null)
const invalid = computed(() => text.value !== '' && parse(text.value) === null)

// Keep the text in sync when the value is changed from outside (presets, swiper, ...).
watch(
  () => props.modelValue,
  (v) => {
    if ((v ?? '') !== (parse(text.value) ?? '')) text.value = toText(v)
  },
)

function onInput(e: Event) {
  const el = e.target as HTMLInputElement
  const raw = el.value.trim()

  // Pasted ISO date (2026-11-01)
  if (/^\d{4}-\d{2}-\d{2}$/.test(raw)) {
    text.value = toText(raw)
    el.value = text.value
    if (parse(text.value)) emit('update:modelValue', raw)
    return
  }

  const digits = raw.replace(/\D/g, '').slice(0, 8)
  let out = digits
  if (digits.length > 4) out = `${digits.slice(0, 2)}.${digits.slice(2, 4)}.${digits.slice(4)}`
  else if (digits.length > 2) out = `${digits.slice(0, 2)}.${digits.slice(2)}`
  text.value = out
  el.value = out

  const iso = parse(out)
  if (iso) emit('update:modelValue', iso)
  else if (out === '') emit('update:modelValue', '')
}

function openPicker() {
  const el = picker.value
  if (!el) return
  try {
    el.showPicker()
  } catch {
    el.focus()
    el.click()
  }
}

function onPick(e: Event) {
  const value = (e.target as HTMLInputElement).value
  text.value = toText(value)
  emit('update:modelValue', value)
}
</script>

<template>
  <label class="block space-y-1.5">
    <span v-if="label" class="text-theme-sm font-medium text-gray-700 dark:text-gray-300">{{ label }}</span>
    <span class="relative block">
      <AppIcon
        v-if="icon"
        :name="icon"
        class="pointer-events-none absolute left-3.5 top-1/2 size-[18px]! -translate-y-1/2 text-gray-400"
      />
      <input
        type="text"
        inputmode="numeric"
        autocomplete="off"
        maxlength="10"
        :value="text"
        :placeholder="placeholder || 'dd.mm.yyyy'"
        class="h-11 w-full rounded-lg border bg-transparent py-2.5 pr-11 text-theme-sm text-gray-800 shadow-theme-xs placeholder:text-gray-400 focus:border-brand-300 focus:outline-hidden focus:ring-3 focus:ring-brand-500/10 dark:text-white/90 dark:placeholder:text-gray-500"
        :class="[invalid ? 'border-error-500' : 'border-gray-300 dark:border-gray-700', icon ? 'pl-10' : 'pl-4']"
        @input="onInput"
      />
      <button
        type="button"
        tabindex="-1"
        class="absolute right-1.5 top-1/2 flex size-8 -translate-y-1/2 items-center justify-center rounded-md text-gray-400 transition hover:bg-gray-100 hover:text-gray-600 dark:hover:bg-white/5 dark:hover:text-gray-300"
        @click.prevent="openPicker"
      >
        <AppIcon name="calendar" class="size-[18px]!" />
      </button>
      <input
        ref="picker"
        type="date"
        tabindex="-1"
        aria-hidden="true"
        :value="modelValue"
        class="pointer-events-none absolute right-0 bottom-0 size-0 opacity-0"
        @change="onPick"
      />
    </span>
    <span v-if="invalid" class="text-theme-xs text-error-500">dd.mm.yyyy</span>
  </label>
</template>
