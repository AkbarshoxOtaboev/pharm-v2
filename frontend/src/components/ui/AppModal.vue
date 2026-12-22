<script setup lang="ts">
withDefaults(defineProps<{ title?: string; open: boolean; size?: 'md' | 'lg' }>(), {
  size: 'md',
})
defineEmits<{ close: [] }>()
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="fixed inset-0 z-99999 flex items-center justify-center p-4"
    >
      <div class="absolute inset-0 bg-gray-900/40" @click="$emit('close')" />
      <div
        class="relative z-10 w-full overflow-y-auto rounded-2xl border border-gray-200 bg-white p-6 shadow-theme-md dark:border-gray-800 dark:bg-gray-dark"
        :class="size === 'lg' ? 'max-h-[95vh] min-h-[min(86vh,820px)] max-w-5xl' : 'max-h-[90vh] max-w-2xl'"
      >
        <div class="mb-4 flex items-center justify-between gap-3">
          <h2 class="flex items-center gap-2.5 text-lg font-semibold text-gray-800 dark:text-white/90">
            <slot name="title">{{ title }}</slot>
          </h2>
          <button
            class="rounded-lg p-2 text-gray-500 hover:bg-gray-100 dark:text-gray-400 dark:hover:bg-white/5"
            type="button"
            @click="$emit('close')"
          >
            ✕
          </button>
        </div>
        <slot />
      </div>
    </div>
  </Teleport>
</template>
