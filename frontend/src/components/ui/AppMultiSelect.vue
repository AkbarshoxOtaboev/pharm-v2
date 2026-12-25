<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import AppIcon from './AppIcon.vue'

export interface MultiSelectOption {
  value: string
  label: string
}

const props = withDefaults(
  defineProps<{
    modelValue?: string[]
    options: MultiSelectOption[]
    label?: string
    placeholder?: string
    allLabel?: string
    disabled?: boolean
    allMeansEvery?: boolean
  }>(),
  {
    modelValue: () => [],
    placeholder: '',
    allLabel: '',
    disabled: false,
    allMeansEvery: false,
  },
)

const emit = defineEmits<{ 'update:modelValue': [value: string[]] }>()

const open = ref(false)
const root = ref<HTMLElement | null>(null)
const button = ref<HTMLButtonElement | null>(null)
const menu = ref<HTMLElement | null>(null)
const menuStyle = ref({ top: '0px', left: '0px', width: '0px' })

const selected = computed(() => props.modelValue || [])
const allSelected = computed(() =>
  props.allMeansEvery
    ? props.options.length > 0 && selected.value.length === props.options.length
    : selected.value.length === 0,
)

const summary = computed(() => {
  if (!selected.value.length) return props.placeholder || props.allLabel
  if (allSelected.value && props.allLabel) return props.allLabel
  if (selected.value.length === 1) {
    return props.options.find((o) => o.value === selected.value[0])?.label || selected.value[0]
  }
  return selected.value
    .map((value) => props.options.find((o) => o.value === value)?.label || value)
    .join(', ')
})

function isChecked(value: string) {
  return selected.value.includes(value)
}

function toggle(value: string) {
  const next = isChecked(value)
    ? selected.value.filter((item) => item !== value)
    : [...selected.value, value]
  emit('update:modelValue', next)
}

function selectAll() {
  emit('update:modelValue', props.allMeansEvery ? props.options.map((option) => option.value) : [])
}

function placeMenu() {
  const el = button.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const maxHeight = 240
  const spaceBelow = window.innerHeight - rect.bottom
  const openUp = spaceBelow < maxHeight + 12 && rect.top > spaceBelow
  const width = Math.max(rect.width, 220)
  const left = Math.min(Math.max(8, rect.left), window.innerWidth - width - 8)
  menuStyle.value = {
    top: openUp ? `${Math.max(8, rect.top - maxHeight - 6)}px` : `${rect.bottom + 6}px`,
    left: `${left}px`,
    width: `${width}px`,
  }
}

async function toggleOpen() {
  if (props.disabled) return
  open.value = !open.value
  if (open.value) {
    await nextTick()
    placeMenu()
  }
}

function close() {
  open.value = false
}

function onDocClick(e: MouseEvent) {
  const target = e.target as Node | null
  if (!target) return
  if (root.value?.contains(target) || menu.value?.contains(target)) return
  close()
}

function onKey(e: KeyboardEvent) {
  if (e.key === 'Escape') close()
}

watch(
  () => props.disabled,
  (disabled) => {
    if (disabled) close()
  },
)

onMounted(() => {
  window.addEventListener('click', onDocClick)
  window.addEventListener('keydown', onKey)
  window.addEventListener('resize', placeMenu)
  window.addEventListener('scroll', placeMenu, true)
})

onBeforeUnmount(() => {
  window.removeEventListener('click', onDocClick)
  window.removeEventListener('keydown', onKey)
  window.removeEventListener('resize', placeMenu)
  window.removeEventListener('scroll', placeMenu, true)
})
</script>

<template>
  <div ref="root" class="block space-y-1.5">
    <span v-if="label" class="text-theme-sm font-medium text-gray-700 dark:text-gray-300">{{ label }}</span>
    <button
      ref="button"
      type="button"
      class="flex h-11 w-full items-center gap-2 rounded-lg border border-gray-300 bg-transparent py-2.5 pl-4 pr-3 text-left text-theme-sm text-gray-800 shadow-theme-xs focus:border-brand-300 focus:outline-hidden focus:ring-3 focus:ring-brand-500/10 disabled:bg-gray-50 dark:border-gray-700 dark:text-white/90 dark:disabled:bg-white/5"
      :disabled="disabled"
      :aria-expanded="open"
      @click="toggleOpen"
    >
      <span class="min-w-0 flex-1 truncate" :class="selected.length ? '' : 'text-gray-500 dark:text-gray-400'">
        {{ summary }}
      </span>
      <AppIcon name="chevron-down" class="size-4 text-gray-400" />
    </button>

    <Teleport to="body">
      <div
        v-if="open"
        ref="menu"
        class="fixed z-[100000] max-h-60 overflow-y-auto rounded-xl border border-gray-200 bg-white py-1 shadow-theme-md dark:border-gray-800 dark:bg-gray-dark"
        :style="menuStyle"
        @click.stop
      >
        <label
          v-if="allLabel"
          class="flex cursor-pointer items-center gap-2.5 px-3 py-2 text-theme-sm text-gray-700 hover:bg-gray-50 dark:text-gray-300 dark:hover:bg-white/5"
        >
          <input
            type="checkbox"
            class="size-4 accent-brand-500"
            :checked="allSelected"
            @change="selectAll"
          />
          {{ allLabel }}
        </label>
        <label
          v-for="option in options"
          :key="option.value"
          class="flex cursor-pointer items-center gap-2.5 px-3 py-2 text-theme-sm text-gray-700 hover:bg-gray-50 dark:text-gray-300 dark:hover:bg-white/5"
        >
          <input
            type="checkbox"
            class="size-4 accent-brand-500"
            :checked="isChecked(option.value)"
            @change="toggle(option.value)"
          />
          <span class="min-w-0">{{ option.label }}</span>
        </label>
        <p v-if="!options.length" class="px-3 py-2 text-theme-sm text-gray-500">{{ placeholder }}</p>
      </div>
    </Teleport>
  </div>
</template>
