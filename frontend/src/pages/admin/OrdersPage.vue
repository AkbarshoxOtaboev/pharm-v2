<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '@/stores/auth.store'
import Swal from 'sweetalert2'
import { enumLabel } from '@/i18n'
import {
  downloadOrdersExcel,
  fetchOrder,
  fetchOrderComments,
  fetchOrders,
  updateOrderStatus,
  type OrderDeliveredInfoResponse,
  type OrderListParams,
} from '@/api/orders.api'
import { fetchCouriers } from '@/api/users.api'
import { fetchDistricts, fetchRegions, type DistrictItem, type RegionItem } from '@/api/locations.api'
import { fetchCategories } from '@/api/categories.api'
import AppButton from '@/components/ui/AppButton.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import AppInput from '@/components/ui/AppInput.vue'
import AppModal from '@/components/ui/AppModal.vue'
import AppMultiSelect from '@/components/ui/AppMultiSelect.vue'
import AppSelect from '@/components/ui/AppSelect.vue'
import AppTextarea from '@/components/ui/AppTextarea.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import DataTable from '@/components/ui/DataTable.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import type { CategoryResponse, OrderDetailResponse, OrderResponse, OrderStatus, UserResponse } from '@/types/api'
import { apiError, dateTime, fileUrl, money, statusSelectClass, statusTone } from '@/utils/format'
import { splitOrderItems } from '@/utils/orderItems'
import { printOrderReceipts, type ReceiptLabels } from '@/utils/printReceipts'

const ORDER_COLUMN_KEYS = [
  'id',
  'customer',
  'phone',
  'region',
  'address',
  'status',
  'amount',
  'courier',
  'createdAt',
  'updatedAt',
  'actions',
] as const
type OrderColumnKey = (typeof ORDER_COLUMN_KEYS)[number]
const COLUMNS_STORAGE_KEY = 'pharm-orders-columns'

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
const PAGE_SIZES = [50, 100, 150, 200] as const

function isStatusLocked(status?: string | null) {
  return LOCKED_STATUSES.includes((status || '').toUpperCase() as OrderStatus)
}

function splitDateTime(v?: string | null) {
  const formatted = dateTime(v)
  if (!formatted) return null
  const [date, time] = formatted.split(' ')
  return { date, time: time || '' }
}

const openMenuOrderId = ref<number | null>(null)
const menuPos = ref({ top: 0, left: 0 })

function closeRowMenu() {
  openMenuOrderId.value = null
}

function toggleRowMenu(orderId: number, event: MouseEvent) {
  if (openMenuOrderId.value === orderId) {
    closeRowMenu()
    return
  }
  const btn = event.currentTarget as HTMLElement | null
  if (!btn) return
  const rect = btn.getBoundingClientRect()
  const menuWidth = 192
  const menuHeight = 136
  const spaceBelow = window.innerHeight - rect.bottom
  const top = spaceBelow < menuHeight + 12 ? Math.max(8, rect.top - menuHeight - 6) : rect.bottom + 6
  const left = Math.min(
    window.innerWidth - menuWidth - 8,
    Math.max(8, rect.right - menuWidth),
  )
  menuPos.value = { top, left }
  openMenuOrderId.value = orderId
}

function handleGlobalKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape') closeRowMenu()
}

function handleGlobalClick(e: MouseEvent) {
  const target = e.target as HTMLElement | null
  if (target?.closest('[data-order-action-menu]') || target?.closest('[data-order-action-trigger]')) {
    return
  }
  closeRowMenu()
}

onMounted(() => {
  window.addEventListener('click', handleGlobalClick)
  window.addEventListener('keydown', handleGlobalKeydown)
  window.addEventListener('scroll', closeRowMenu, true)
  window.addEventListener('resize', closeRowMenu)
})

onBeforeUnmount(() => {
  window.removeEventListener('click', handleGlobalClick)
  window.removeEventListener('keydown', handleGlobalKeydown)
  window.removeEventListener('scroll', closeRowMenu, true)
  window.removeEventListener('resize', closeRowMenu)
})

function toIsoDate(d: Date) {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function defaultDateRange() {
  const now = new Date()
  return {
    from: toIsoDate(new Date(now.getFullYear(), now.getMonth(), 1)),
    to: toIsoDate(now),
  }
}

const { t } = useI18n()
const auth = useAuthStore()
const readOnly = computed(() => auth.role === 'VIEWER')
const orders = ref<OrderResponse[]>([])
const couriers = ref<UserResponse[]>([])
const loading = ref(false)
const error = ref('')
const page = ref(0)
const size = ref('50')
const totalPages = ref(0)
const totalElements = ref(0)

const phone = ref('')
const statuses = ref<string[]>([])
const courierId = ref('')
const regionId = ref('')
const districtId = ref('')
const regions = ref<RegionItem[]>([])
const allDistricts = ref<DistrictItem[]>([])
const categories = ref<CategoryResponse[]>([])
const dateDefaults = defaultDateRange()
const fromDate = ref(dateDefaults.from)
const toDate = ref(dateDefaults.to)

const filteredDistricts = computed(() => {
  if (!regionId.value) return allDistricts.value
  const rid = Number(regionId.value)
  return allDistricts.value.filter((d) => d.regionId === rid)
})

const statusFilterOptions = computed(() =>
  ORDER_STATUSES.filter((s) => !(readOnly.value && s === 'DELETED')).map((s) => ({
    value: s,
    label: enumLabel('orderStatus', s),
  })),
)

function defaultColumns(): Record<OrderColumnKey, boolean> {
  return Object.fromEntries(ORDER_COLUMN_KEYS.map((key) => [key, true])) as Record<OrderColumnKey, boolean>
}

function loadColumns(): Record<OrderColumnKey, boolean> {
  const base = defaultColumns()
  try {
    const raw = localStorage.getItem(COLUMNS_STORAGE_KEY)
    if (!raw) return base
    const parsed = JSON.parse(raw) as Partial<Record<OrderColumnKey, boolean>>
    for (const key of ORDER_COLUMN_KEYS) {
      if (typeof parsed[key] === 'boolean') base[key] = parsed[key]!
    }
    if (!ORDER_COLUMN_KEYS.some((key) => base[key])) return defaultColumns()
  } catch {
    /* ignore */
  }
  return base
}

const columnsOpen = ref(false)
const visibleColumns = ref<Record<OrderColumnKey, boolean>>(loadColumns())

watch(
  visibleColumns,
  (value) => {
    try {
      localStorage.setItem(COLUMNS_STORAGE_KEY, JSON.stringify(value))
    } catch {
      /* ignore */
    }
  },
  { deep: true },
)

const columnDefs = computed(() => [
  { key: 'id' as const, label: t('common.id') },
  { key: 'customer' as const, label: t('common.customer') },
  { key: 'phone' as const, label: t('common.phone') },
  { key: 'region' as const, label: `${t('locations.region')} / ${t('locations.place')}` },
  { key: 'address' as const, label: t('common.address') },
  { key: 'status' as const, label: t('common.status') },
  { key: 'amount' as const, label: t('common.amount') },
  { key: 'courier' as const, label: t('common.courier') },
  { key: 'createdAt' as const, label: t('common.createdAt') },
  { key: 'updatedAt' as const, label: t('common.updatedAt') },
  { key: 'actions' as const, label: t('common.actions') },
])

function colOn(key: OrderColumnKey) {
  return visibleColumns.value[key]
}

function setColumn(key: OrderColumnKey, on: boolean) {
  if (!on && ORDER_COLUMN_KEYS.filter((item) => visibleColumns.value[item]).length <= 1) return
  visibleColumns.value = { ...visibleColumns.value, [key]: on }
}

function showAllColumns() {
  visibleColumns.value = defaultColumns()
}

const excelOpen = ref(false)
const excelCourierIds = ref<string[]>([])
const excelStatuses = ref<string[]>([])
const excelRegionIds = ref<string[]>([])
const excelDistrictIds = ref<string[]>([])
const excelCategoryIds = ref<string[]>([])
const excelFromDate = ref(dateDefaults.from)
const excelToDate = ref(dateDefaults.to)
const excelOrders = ref<OrderResponse[]>([])
const excelLoading = ref(false)
const excelError = ref('')
const exporting = ref(false)
let excelLoadSeq = 0
let excelFilterSilent = false

const canDownloadExcel = computed(
  () => Boolean(excelCourierIds.value.length && excelFromDate.value && excelToDate.value && excelOrders.value.length && !excelLoading.value),
)

const detailOpen = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detail = ref<OrderDetailResponse | null>(null)
const detailItemGroups = computed(() => splitOrderItems(detail.value?.items))
const detailNotes = ref<OrderDeliveredInfoResponse[]>([])
const statusSaving = ref(false)
const newStatus = ref('')
const statusComment = ref('')

const commentsOpen = ref(false)
const commentsLoading = ref(false)
const commentsError = ref('')
const comments = ref<OrderDeliveredInfoResponse[]>([])
const commentsOrderId = ref<number | null>(null)

const printOpen = ref(false)
const printLoading = ref(false)
const printBusy = ref(false)
const printError = ref('')
const printCourierId = ref('')
const printStatuses = ref<string[]>([])
const printRegionIds = ref<string[]>([])
const printDistrictIds = ref<string[]>([])
const printFromDate = ref(dateDefaults.from)
const printToDate = ref(dateDefaults.to)
const printOrders = ref<OrderResponse[]>([])
const printSelected = ref<number[]>([])
const printingId = ref<number | null>(null)

let filterTimer: ReturnType<typeof setTimeout> | null = null
let printLoadSeq = 0
let printFilterSilent = false

async function load() {
  loading.value = true
  error.value = ''
  try {
    const params: OrderListParams = {
      page: page.value,
      size: Number(size.value) || 50,
    }
    if (phone.value.trim()) params.phone = phone.value.trim()
    if (statuses.value.length) params.statuses = statuses.value as OrderStatus[]
    if (courierId.value) params.userId = Number(courierId.value)
    if (regionId.value) params.regionId = Number(regionId.value)
    if (districtId.value) params.districtId = Number(districtId.value)
    if (fromDate.value) params.fromDate = fromDate.value
    if (toDate.value) params.toDate = toDate.value

    const res = await fetchOrders(params)
    orders.value = res.data || []
    totalPages.value = res.meta?.totalPages ?? 1
    totalElements.value = res.meta?.totalElements ?? orders.value.length
  } catch (e) {
    error.value = apiError(e, 'errors.loadOrders')
  } finally {
    loading.value = false
  }
}

function scheduleLoad(resetPage = true) {
  if (filterTimer) clearTimeout(filterTimer)
  filterTimer = setTimeout(() => {
    if (resetPage) page.value = 0
    load()
  }, 350)
}

function resetFilters() {
  phone.value = ''
  statuses.value = []
  courierId.value = ''
  regionId.value = ''
  districtId.value = ''
  const range = defaultDateRange()
  fromDate.value = range.from
  toDate.value = range.to
  size.value = '50'
  page.value = 0
  load()
}

watch([phone, statuses, courierId, regionId, districtId, fromDate, toDate], () => scheduleLoad(true), { deep: true })
watch(size, () => scheduleLoad(true))
watch(regionId, () => {
  if (districtId.value && !filteredDistricts.value.some((d) => String(d.id) === districtId.value)) {
    districtId.value = ''
  }
})

async function loadExcelOrders() {
  if (!excelCourierIds.value.length) {
    excelLoadSeq += 1
    excelLoading.value = false
    excelOrders.value = []
    excelError.value = ''
    return
  }
  const seq = ++excelLoadSeq
  excelLoading.value = true
  excelError.value = ''
  excelOrders.value = []
  const started = Date.now()
  try {
    const params: OrderListParams = {
      page: 0,
      size: -1,
      userIds: excelCourierIds.value.map(Number),
    }
    if (excelStatuses.value.length) params.statuses = excelStatuses.value as OrderStatus[]
    if (excelRegionIds.value.length) params.regionIds = excelRegionIds.value.map(Number)
    if (excelDistrictIds.value.length) params.districtIds = excelDistrictIds.value.map(Number)
    if (excelCategoryIds.value.length) params.categoryIds = excelCategoryIds.value.map(Number)
    if (excelFromDate.value) params.fromDate = excelFromDate.value
    if (excelToDate.value) params.toDate = excelToDate.value
    const res = await fetchOrders(params)
    if (seq !== excelLoadSeq) return
    const wait = Math.max(0, 320 - (Date.now() - started))
    if (wait) await new Promise((resolve) => setTimeout(resolve, wait))
    if (seq !== excelLoadSeq) return
    const rows = res.data || []
    excelOrders.value = excelStatuses.value.length ? rows : rows.filter((o) => o.orderStatus !== 'DELETED')
  } catch (e) {
    if (seq !== excelLoadSeq) return
    excelError.value = apiError(e, 'errors.loadOrders')
    excelOrders.value = []
  } finally {
    if (seq === excelLoadSeq) excelLoading.value = false
  }
}

function openExcelModal() {
  excelFilterSilent = true
  excelError.value = ''
  excelOrders.value = []
  excelLoading.value = false
  excelCourierIds.value = []
  excelStatuses.value = [...statuses.value]
  excelRegionIds.value = regionId.value ? [regionId.value] : []
  excelDistrictIds.value = districtId.value ? [districtId.value] : []
  excelCategoryIds.value = []
  excelFromDate.value = fromDate.value
  excelToDate.value = toDate.value
  excelOpen.value = true
  void nextTick(() => {
    excelFilterSilent = false
  })
}

watch(
  [excelCourierIds, excelStatuses, excelRegionIds, excelDistrictIds, excelCategoryIds, excelFromDate, excelToDate],
  () => {
    if (excelOpen.value && !excelFilterSilent) void loadExcelOrders()
  },
  { deep: true },
)

async function exportExcel() {
  if (!canDownloadExcel.value) return
  exporting.value = true
  excelError.value = ''
  try {
    await downloadOrdersExcel({
      userIds: excelCourierIds.value.map(Number),
      regionIds: excelRegionIds.value.length ? excelRegionIds.value.map(Number) : undefined,
      districtIds: excelDistrictIds.value.length ? excelDistrictIds.value.map(Number) : undefined,
      categoryIds: excelCategoryIds.value.length ? excelCategoryIds.value.map(Number) : undefined,
      statuses: excelStatuses.value.length ? (excelStatuses.value as OrderStatus[]) : undefined,
      fromDate: excelFromDate.value,
      toDate: excelToDate.value,
    })
    excelOpen.value = false
  } catch (e) {
    excelError.value = apiError(e, 'errors.exportFailed')
  } finally {
    exporting.value = false
  }
}

async function openDetail(id: number) {
  detailOpen.value = true
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  detailNotes.value = []
  try {
    const [res, notesRes] = await Promise.all([fetchOrder(id), fetchOrderComments(id)])
    detail.value = res.data
    detailNotes.value = notesRes.data || []
    newStatus.value = res.data?.status || ''
    statusComment.value = ''
  } catch (e) {
    detailError.value = apiError(e, 'errors.loadOrderDetail')
  } finally {
    detailLoading.value = false
  }
}

async function openComments(id: number) {
  commentsOpen.value = true
  commentsOrderId.value = id
  commentsLoading.value = true
  commentsError.value = ''
  comments.value = []
  try {
    const res = await fetchOrderComments(id)
    comments.value = res.data || []
  } catch (e) {
    commentsError.value = apiError(e, 'errors.loadOrderDetail')
  } finally {
    commentsLoading.value = false
  }
}

function receiptLabels(): ReceiptLabels {
  return {
    title: t('orders.receipt'),
    number: t('common.number'),
    date: t('common.date'),
    customer: t('common.customer'),
    phone: t('common.phone'),
    address: t('common.address'),
    place: t('locations.place'),
    house: t('common.house'),
    entrance: t('common.entrance'),
    apartment: t('common.apartment'),
    floor: t('common.floor'),
    orientation: t('common.orientation'),
    courier: t('common.courier'),
    product: t('common.product'),
    quantity: t('common.quantity'),
    price: t('common.price'),
    amount: t('common.amount'),
    bonus: t('common.bonus'),
    total: t('common.total'),
    empty: t('common.empty'),
  }
}

async function detailsOf(ids: number[]) {
  const details = []
  for (let i = 0; i < ids.length; i += 8) {
    const chunk = await Promise.all(
      ids.slice(i, i + 8).map(async (id) => {
        const res = await fetchOrder(id)
        return res.data
      }),
    )
    for (const row of chunk) {
      if (row) details.push(row)
    }
  }
  return details
}

async function printIds(ids: number[]) {
  if (!ids.length) {
    printError.value = t('orders.printEmpty')
    return false
  }
  const details = await detailsOf(ids)
  const opened = printOrderReceipts(details, receiptLabels())
  if (!opened) printError.value = t('orders.printFailed')
  return opened
}

async function printOne(id: number) {
  printingId.value = id
  error.value = ''
  try {
    const opened = await printIds([id])
    if (!opened) error.value = printError.value
  } catch (e) {
    error.value = apiError(e, 'errors.loadOrderDetail')
  } finally {
    printingId.value = null
  }
}

async function loadPrintOrders() {
  if (!printCourierId.value) {
    printLoadSeq += 1
    printLoading.value = false
    printOrders.value = []
    printSelected.value = []
    printError.value = ''
    return
  }
  const seq = ++printLoadSeq
  printLoading.value = true
  printError.value = ''
  printOrders.value = []
  const started = Date.now()
  try {
    const params: OrderListParams = { page: 0, size: -1, userId: Number(printCourierId.value) }
    if (printStatuses.value.length) params.statuses = printStatuses.value as OrderStatus[]
    if (printRegionIds.value.length) params.regionIds = printRegionIds.value.map(Number)
    if (printDistrictIds.value.length) params.districtIds = printDistrictIds.value.map(Number)
    if (printFromDate.value) params.fromDate = printFromDate.value
    if (printToDate.value) params.toDate = printToDate.value
    const res = await fetchOrders(params)
    if (seq !== printLoadSeq) return
    const wait = Math.max(0, 320 - (Date.now() - started))
    if (wait) await new Promise((resolve) => setTimeout(resolve, wait))
    if (seq !== printLoadSeq) return
    printOrders.value = res.data || []
    printSelected.value = printSelected.value.filter((id) => printOrders.value.some((o) => o.id === id))
  } catch (e) {
    if (seq !== printLoadSeq) return
    printError.value = apiError(e, 'errors.loadOrders')
    printOrders.value = []
  } finally {
    if (seq === printLoadSeq) printLoading.value = false
  }
}

function openPrintModal() {
  printSelected.value = []
  printOrders.value = []
  printError.value = ''
  printLoading.value = false
  printFilterSilent = true
  printCourierId.value = ''
  printStatuses.value = [...statuses.value]
  printRegionIds.value = regionId.value ? [regionId.value] : []
  printDistrictIds.value = districtId.value ? [districtId.value] : []
  printFromDate.value = fromDate.value
  printToDate.value = toDate.value
  printOpen.value = true
  void nextTick(() => {
    printFilterSilent = false
  })
}

function togglePrinted(id: number) {
  printSelected.value = printSelected.value.includes(id)
    ? printSelected.value.filter((item) => item !== id)
    : [...printSelected.value, id]
}

function togglePrintAll() {
  const ids = printOrders.value.map((o) => o.id)
  const allOn = ids.length > 0 && ids.every((id) => printSelected.value.includes(id))
  printSelected.value = allOn ? [] : ids
}

async function printChosen() {
  if (!printSelected.value.length) {
    printError.value = t('orders.printEmpty')
    return
  }
  printBusy.value = true
  printError.value = ''
  try {
    const opened = await printIds(printSelected.value)
    if (opened) printOpen.value = false
  } catch (e) {
    printError.value = apiError(e, 'errors.loadOrderDetail')
  } finally {
    printBusy.value = false
  }
}

const excelCourierOptions = computed(() =>
  couriers.value.map((c) => ({ value: String(c.id), label: c.fullName })),
)

const excelFilteredDistricts = computed(() => {
  if (!excelRegionIds.value.length) return allDistricts.value
  const selected = new Set(excelRegionIds.value.map(Number))
  return allDistricts.value.filter((d) => selected.has(d.regionId))
})

const excelRegionOptions = computed(() =>
  regions.value.map((r) => ({ value: String(r.id), label: r.name })),
)

const excelDistrictOptions = computed(() =>
  excelFilteredDistricts.value.map((d) => ({
    value: String(d.id),
    label: d.regionName ? `${d.regionName} — ${d.name}` : d.name,
  })),
)

const excelCategoryOptions = computed(() =>
  categories.value.map((c) => ({ value: String(c.id), label: c.name })),
)

const excelSelectedChips = computed(() => {
  const chips: { key: string; label: string; clear: () => void }[] = []
  for (const id of excelCourierIds.value) {
    const label = couriers.value.find((c) => String(c.id) === id)?.fullName || id
    chips.push({
      key: `courier-${id}`,
      label,
      clear: () => {
        excelCourierIds.value = excelCourierIds.value.filter((item) => item !== id)
      },
    })
  }
  for (const id of excelRegionIds.value) {
    const label = regions.value.find((r) => String(r.id) === id)?.name || id
    chips.push({
      key: `region-${id}`,
      label,
      clear: () => {
        excelRegionIds.value = excelRegionIds.value.filter((item) => item !== id)
      },
    })
  }
  for (const id of excelDistrictIds.value) {
    const district = allDistricts.value.find((d) => String(d.id) === id)
    chips.push({
      key: `district-${id}`,
      label: district?.name || id,
      clear: () => {
        excelDistrictIds.value = excelDistrictIds.value.filter((item) => item !== id)
      },
    })
  }
  for (const id of excelCategoryIds.value) {
    const label = categories.value.find((c) => String(c.id) === id)?.name || id
    chips.push({
      key: `category-${id}`,
      label,
      clear: () => {
        excelCategoryIds.value = excelCategoryIds.value.filter((item) => item !== id)
      },
    })
  }
  return chips
})

watch(excelRegionIds, () => {
  const allowed = new Set(excelFilteredDistricts.value.map((d) => String(d.id)))
  const next = excelDistrictIds.value.filter((id) => allowed.has(id))
  if (next.length !== excelDistrictIds.value.length) excelDistrictIds.value = next
})

const printFilteredDistricts = computed(() => {
  if (!printRegionIds.value.length) return allDistricts.value
  const selected = new Set(printRegionIds.value.map(Number))
  return allDistricts.value.filter((d) => selected.has(d.regionId))
})

const printRegionOptions = computed(() =>
  regions.value.map((r) => ({ value: String(r.id), label: r.name })),
)

const printDistrictOptions = computed(() =>
  printFilteredDistricts.value.map((d) => ({
    value: String(d.id),
    label: d.regionName ? `${d.regionName} — ${d.name}` : d.name,
  })),
)

watch(printRegionIds, () => {
  const allowed = new Set(printFilteredDistricts.value.map((d) => String(d.id)))
  const next = printDistrictIds.value.filter((id) => allowed.has(id))
  if (next.length !== printDistrictIds.value.length) printDistrictIds.value = next
})

watch([printCourierId, printStatuses, printRegionIds, printDistrictIds, printFromDate, printToDate], () => {
  if (printOpen.value && !printFilterSilent) void loadPrintOrders()
}, { deep: true })

async function saveStatus() {
  if (!detail.value?.orderId || !newStatus.value) return
  if (isStatusLocked(detail.value.status)) return
  if (newStatus.value === detail.value.status) return
  statusSaving.value = true
  detailError.value = ''
  try {
    await updateOrderStatus(detail.value.orderId, newStatus.value, statusComment.value)
    statusComment.value = ''
    await openDetail(detail.value.orderId)
    await load()
  } catch (e) {
    detailError.value = apiError(e, 'errors.updateStatus')
  } finally {
    statusSaving.value = false
  }
}

async function onRowStatusChange(order: OrderResponse, event: Event) {
  const select = event.target as HTMLSelectElement
  const next = select.value as OrderStatus
  const prev = (order.orderStatus || 'NEW') as OrderStatus

  if (isStatusLocked(prev)) {
    select.value = prev
    return
  }

  if (!next || next === prev) {
    select.value = prev
    return
  }

  const result = await Swal.fire({
    title: t('orders.confirmStatusTitle'),
    text: t('orders.confirmStatusText', {
      id: order.id,
      from: enumLabel('orderStatus', prev),
      to: enumLabel('orderStatus', next),
    }),
    icon: 'question',
    input: 'textarea',
    inputLabel: t('orders.statusComment'),
    inputPlaceholder: t('orders.statusCommentPlaceholder'),
    inputAttributes: { maxlength: '200' },
    showCancelButton: true,
    confirmButtonText: t('common.save'),
    cancelButtonText: t('common.cancel'),
    confirmButtonColor: '#465fff',
    cancelButtonColor: '#98a2b3',
    reverseButtons: true,
  })

  if (!result.isConfirmed) {
    select.value = prev
    return
  }

  try {
    await updateOrderStatus(order.id, next, typeof result.value === 'string' ? result.value : '')
    order.orderStatus = next
    await Swal.fire({
      icon: 'success',
      title: t('orders.statusUpdated'),
      timer: 1400,
      showConfirmButton: false,
    })
  } catch (e) {
    select.value = prev
    await Swal.fire({
      icon: 'error',
      title: apiError(e, 'errors.updateStatus'),
    })
  }
}

onMounted(async () => {
  try {
    const [courierRes, regionRes, districtRes, categoryRes] = await Promise.all([
      fetchCouriers(),
      fetchRegions(),
      fetchDistricts(),
      fetchCategories(),
    ])
    couriers.value = courierRes.data || []
    regions.value = regionRes.data || []
    allDistricts.value = districtRes.data || []
    categories.value = categoryRes.data || []
  } catch {
    couriers.value = []
    regions.value = []
    allDistricts.value = []
    categories.value = []
  }
  await load()
})
</script>

<template>
  <div>
    <PageHeader :title="t('orders.title')" :subtitle="t('orders.subtitle')">
      <template #actions>
        <AppButton variant="secondary" @click="columnsOpen = true">
          <AppIcon name="settings" class="size-4.5" />
          {{ t('orders.columns') }}
        </AppButton>
        <AppButton variant="success" @click="openExcelModal">
          <AppIcon name="download" class="size-4.5" />
          {{ t('orders.exportExcel') }}
        </AppButton>
        <AppButton v-if="!readOnly" variant="secondary" @click="openPrintModal">{{ t('orders.printChecks') }}</AppButton>
        <AppButton v-if="!readOnly" @click="$router.push('/admin/orders/create')">{{ t('orders.newOrder') }}</AppButton>
      </template>
    </PageHeader>

    <div class="mb-4 rounded-2xl border border-gray-200 bg-white p-4 shadow-theme-xs dark:border-gray-800 dark:bg-white/[0.03]">
      <div class="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-4 2xl:grid-cols-8">
        <AppInput v-model="phone" :label="t('common.phone')" placeholder="+998..." />
        <AppMultiSelect
          v-model="statuses"
          :label="t('common.status')"
          :options="statusFilterOptions"
          :placeholder="t('common.all')"
          :all-label="t('common.all')"
        />
        <AppSelect v-model="courierId" :label="t('common.courier')">
          <option value="">{{ t('common.all') }}</option>
          <option v-for="c in couriers" :key="c.id" :value="String(c.id)">{{ c.fullName }}</option>
        </AppSelect>
        <AppSelect v-model="regionId" :label="t('locations.region')">
          <option value="">{{ t('common.all') }}</option>
          <option v-for="r in regions" :key="r.id" :value="String(r.id)">{{ r.name }}</option>
        </AppSelect>
        <AppSelect v-model="districtId" :label="t('locations.place')">
          <option value="">{{ t('common.all') }}</option>
          <option v-for="d in filteredDistricts" :key="d.id" :value="String(d.id)">
            {{ d.regionName ? `${d.regionName} — ${d.name}` : d.name }}
          </option>
        </AppSelect>
        <AppInput v-model="fromDate" :label="t('common.from')" type="date" />
        <AppInput v-model="toDate" :label="t('common.to')" type="date" />
        <div class="flex items-end gap-2">
          <AppSelect v-model="size" :label="t('common.limit')" class="min-w-0 flex-1">
            <option v-for="n in PAGE_SIZES" :key="n" :value="String(n)">{{ n }}</option>
          </AppSelect>
          <button
            type="button"
            class="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-lg border border-gray-200 text-gray-600 transition hover:bg-gray-50 dark:border-gray-700 dark:text-gray-300 dark:hover:bg-white/5"
            :title="t('common.clear')"
            @click="resetFilters"
          >
            <svg class="size-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <path d="M3 6h18" stroke-linecap="round" />
              <path d="M8 6V4h8v2" stroke-linecap="round" />
              <path d="M19 6l-1 14H6L5 6" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M10 11v6M14 11v6" stroke-linecap="round" />
            </svg>
          </button>
        </div>
      </div>
    </div>

    <div
      v-if="error"
      class="mb-4 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
    >
      {{ error }}
    </div>

    <div
      v-if="!columnDefs.some((col) => colOn(col.key))"
      class="rounded-2xl border border-dashed border-gray-200 px-5 py-6 text-center text-theme-sm text-gray-500 dark:border-gray-800 dark:text-gray-400"
    >
      {{ t('orders.noColumns') }}
    </div>
    <DataTable
      v-else
      :loading="loading"
      :empty="!loading && !orders.length ? t('orders.notFound') : undefined"
    >
      <template #head>
        <th v-if="colOn('id')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.id') }}</th>
        <th v-if="colOn('customer')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.customer') }}</th>
        <th v-if="colOn('phone')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.phone') }}</th>
        <th v-if="colOn('region')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('locations.region') }} / {{ t('locations.place') }}</th>
        <th v-if="colOn('address')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.address') }}</th>
        <th v-if="colOn('status')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.status') }}</th>
        <th v-if="colOn('amount')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.amount') }}</th>
        <th v-if="colOn('courier')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.courier') }}</th>
        <th v-if="colOn('createdAt')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.createdAt') }}</th>
        <th v-if="colOn('updatedAt')" class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.updatedAt') }}</th>
        <th v-if="colOn('actions')" class="sticky right-0 z-10 whitespace-nowrap bg-gray-50 px-5 py-3 text-right text-theme-xs font-medium text-gray-500 dark:bg-gray-dark dark:text-gray-400">{{ t('common.actions') }}</th>
      </template>
      <tr v-for="o in orders" :key="o.id">
        <td v-if="colOn('id')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ o.id }}</td>
        <td v-if="colOn('customer')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ o.customerName || t('common.empty') }}</td>
        <td v-if="colOn('phone')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ o.customerPhone || t('common.empty') }}</td>
        <td v-if="colOn('region')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <div v-if="o.regionName || o.districtName" class="flex flex-col leading-snug">
            <span v-if="o.regionName" class="font-medium text-gray-800 dark:text-white/90">{{ o.regionName }}</span>
            <span v-if="o.districtName" class="text-theme-xs text-gray-500 dark:text-gray-400">{{ o.districtName }}</span>
          </div>
          <span v-else>{{ t('common.empty') }}</span>
        </td>
        <td v-if="colOn('address')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <span
            class="block max-w-64 whitespace-normal break-words leading-snug"
            :title="o.address || undefined"
          >
            {{ o.address || t('common.empty') }}
          </span>
        </td>
        <td v-if="colOn('status')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">
          <AppBadge v-if="readOnly" :tone="statusTone(o.orderStatus)">{{ enumLabel('orderStatus', o.orderStatus, t('common.empty')) }}</AppBadge>
          <select
            v-else
            class="h-9 min-w-36 rounded-lg border px-2.5 text-theme-sm font-medium shadow-theme-xs focus:outline-hidden focus:ring-3 disabled:cursor-not-allowed disabled:opacity-80"
            :class="statusSelectClass(o.orderStatus || 'NEW')"
            :value="o.orderStatus || 'NEW'"
            :disabled="isStatusLocked(o.orderStatus)"
            @change="onRowStatusChange(o, $event)"
          >
            <option v-for="s in ORDER_STATUSES" :key="s" :value="s">{{ enumLabel('orderStatus', s) }}</option>
          </select>
        </td>
        <td v-if="colOn('amount')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ money(o.totalSum) }}</td>
        <td v-if="colOn('courier')" class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ o.courierName || t('common.empty') }}</td>
        <td v-if="colOn('createdAt')" class="whitespace-nowrap px-5 py-3 tabular-nums" :title="dateTime(o.createdAt) || undefined">
          <div v-if="splitDateTime(o.createdAt)" class="flex flex-col leading-snug">
            <span class="text-theme-sm font-medium text-gray-800 dark:text-white/90">{{ splitDateTime(o.createdAt)?.date }}</span>
            <span v-if="splitDateTime(o.createdAt)?.time" class="text-theme-xs text-gray-500 dark:text-gray-400">{{ splitDateTime(o.createdAt)?.time }}</span>
          </div>
          <span v-else class="text-theme-sm text-gray-400 dark:text-gray-500">{{ t('common.empty') }}</span>
        </td>
        <td v-if="colOn('updatedAt')" class="whitespace-nowrap px-5 py-3 tabular-nums" :title="dateTime(o.updatedAt) || undefined">
          <div v-if="splitDateTime(o.updatedAt)" class="flex flex-col leading-snug">
            <span class="text-theme-sm font-medium text-gray-800 dark:text-white/90">{{ splitDateTime(o.updatedAt)?.date }}</span>
            <span v-if="splitDateTime(o.updatedAt)?.time" class="text-theme-xs text-gray-500 dark:text-gray-400">{{ splitDateTime(o.updatedAt)?.time }}</span>
          </div>
          <span v-else class="text-theme-sm text-gray-400 dark:text-gray-500">{{ t('common.empty') }}</span>
        </td>
        <td v-if="colOn('actions')" class="sticky right-0 z-10 whitespace-nowrap bg-white px-5 py-3 text-right text-theme-sm text-gray-700 dark:bg-gray-dark dark:text-gray-300">
          <button
            type="button"
            data-order-action-trigger
            class="inline-flex size-9 items-center justify-center rounded-lg border border-gray-200 text-gray-600 transition hover:bg-gray-50 dark:border-gray-700 dark:text-gray-300 dark:hover:bg-white/5"
            :aria-expanded="openMenuOrderId === o.id"
            :title="t('common.actions')"
            @click.stop="toggleRowMenu(o.id, $event)"
          >
            <svg class="size-5" viewBox="0 0 24 24" fill="currentColor">
              <circle cx="12" cy="5" r="1.75" />
              <circle cx="12" cy="12" r="1.75" />
              <circle cx="12" cy="19" r="1.75" />
            </svg>
          </button>
        </td>
      </tr>
    </DataTable>

    <AppModal :open="columnsOpen" :title="t('orders.columns')" @close="columnsOpen = false">
      <p class="mb-4 text-theme-sm text-gray-500 dark:text-gray-400">{{ t('orders.columnsHint') }}</p>
      <div class="space-y-2">
        <label
          v-for="col in columnDefs"
          :key="col.key"
          class="flex cursor-pointer items-center gap-3 rounded-xl border border-gray-200 px-4 py-3 text-theme-sm text-gray-800 transition hover:bg-gray-50 dark:border-gray-800 dark:text-white/90 dark:hover:bg-white/5"
        >
          <input
            type="checkbox"
            class="size-4 rounded border-gray-300 text-brand-500 focus:ring-brand-500/30 dark:border-gray-600 dark:bg-gray-800"
            :checked="colOn(col.key)"
            @change="setColumn(col.key, ($event.target as HTMLInputElement).checked)"
          />
          <span>{{ col.label }}</span>
        </label>
      </div>
      <div class="mt-5 flex flex-wrap justify-end gap-2">
        <AppButton variant="secondary" @click="showAllColumns">{{ t('orders.showAllColumns') }}</AppButton>
        <AppButton @click="columnsOpen = false">{{ t('common.save') }}</AppButton>
      </div>
    </AppModal>

    <Teleport to="body">
      <div
        v-if="openMenuOrderId !== null"
        data-order-action-menu
        class="fixed z-50 w-48 rounded-xl border border-gray-200 bg-white p-1.5 shadow-lg dark:border-gray-700 dark:bg-gray-900"
        :style="{ top: `${menuPos.top}px`, left: `${menuPos.left}px` }"
      >
        <button
          v-if="!readOnly"
          type="button"
          class="flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-theme-sm text-gray-700 transition hover:bg-gray-100 disabled:opacity-50 dark:text-gray-200 dark:hover:bg-white/5"
          :disabled="printingId === openMenuOrderId"
          @click="printOne(openMenuOrderId); closeRowMenu()"
        >
          <svg class="size-4 shrink-0 text-gray-500 dark:text-gray-400" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
            <path d="M6 9V3h12v6" stroke-linejoin="round" />
            <path d="M6 18H4.5A1.5 1.5 0 0 1 3 16.5v-5A1.5 1.5 0 0 1 4.5 10h15a1.5 1.5 0 0 1 1.5 1.5v5a1.5 1.5 0 0 1-1.5 1.5H18" stroke-linejoin="round" />
            <path d="M6 14h12v7H6v-7Z" stroke-linejoin="round" />
          </svg>
          <span>{{ t('orders.printOne') }}</span>
        </button>
        <button
          type="button"
          class="flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-theme-sm text-gray-700 transition hover:bg-gray-100 dark:text-gray-200 dark:hover:bg-white/5"
          @click="openDetail(openMenuOrderId); closeRowMenu()"
        >
          <svg class="size-4 shrink-0 text-gray-500 dark:text-gray-400" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
            <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z" />
            <circle cx="12" cy="12" r="3" />
          </svg>
          <span>{{ t('common.view') }}</span>
        </button>
        <button
          type="button"
          class="flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-theme-sm text-gray-700 transition hover:bg-gray-100 dark:text-gray-200 dark:hover:bg-white/5"
          @click="openComments(openMenuOrderId); closeRowMenu()"
        >
          <svg class="size-4 shrink-0 text-gray-500 dark:text-gray-400" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
            <path d="M21 12a8 8 0 0 1-8 8H7l-4 3V12a8 8 0 1 1 18 0Z" stroke-linejoin="round" />
          </svg>
          <span>{{ t('common.comment') }}</span>
        </button>
      </div>
    </Teleport>

    <div class="mt-4 flex flex-wrap items-center justify-between gap-3">
      <p class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('common.total') }}: {{ totalElements }}</p>
      <div class="flex items-center gap-2">
        <AppButton
          size="sm"
          variant="secondary"
          :disabled="page <= 0"
          @click="page--; load()"
        >
          {{ t('common.previous') }}
        </AppButton>
        <span class="text-theme-sm text-gray-600 dark:text-gray-400">{{ page + 1 }} / {{ totalPages || 1 }}</span>
        <AppButton
          size="sm"
          variant="secondary"
          :disabled="page + 1 >= totalPages"
          @click="page++; load()"
        >
          {{ t('common.next') }}
        </AppButton>
      </div>
    </div>

    <AppModal
      :open="detailOpen"
      :title="t('orders.detail')"
      @close="detailOpen = false"
    >
      <div v-if="detailLoading" class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('common.loading') }}</div>
      <div
        v-else-if="detailError"
        class="mb-3 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
      >
        {{ detailError }}
      </div>
      <template v-else-if="detail">
        <div class="mb-4 grid grid-cols-1 gap-2 text-theme-sm text-gray-700 sm:grid-cols-2 dark:text-gray-300">
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.id') }}:</span> {{ detail.orderId }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.number') }}:</span> {{ detail.orderNumber || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.customer') }}:</span> {{ detail.fullName || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.phone') }}:</span> {{ detail.phone || t('common.empty') }}</p>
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
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.courier') }}:</span> {{ detail.courier?.fullName || t('common.empty') }}</p>
          <p><span class="text-gray-500 dark:text-gray-400">{{ t('common.amount') }}:</span> {{ money(detail.totalAmount) }}</p>
        </div>

        <div v-if="!readOnly && !isStatusLocked(detail.status)" class="mb-4 space-y-3">
          <div class="flex flex-wrap items-end gap-2">
            <AppSelect v-model="newStatus" :label="t('common.status')" class="min-w-48 flex-1">
              <option v-for="s in ORDER_STATUSES" :key="s" :value="s">{{ enumLabel('orderStatus', s) }}</option>
            </AppSelect>
            <AppButton :loading="statusSaving" @click="saveStatus">{{ t('common.save') }}</AppButton>
          </div>
          <AppTextarea
            v-model="statusComment"
            :label="t('orders.statusComment')"
            :placeholder="t('orders.statusCommentPlaceholder')"
            :maxlength="200"
            :rows="2"
          />
        </div>
        <p v-else class="mb-4 text-theme-sm text-gray-500 dark:text-gray-400">
          {{ t('common.status') }}: {{ enumLabel('orderStatus', detail.status) }}
        </p>

        <h3 class="mb-2 text-theme-sm font-semibold text-gray-800 dark:text-white/90">{{ t('orders.products') }}</h3>
        <div class="overflow-hidden rounded-xl border border-gray-200 dark:border-gray-800">
          <table class="min-w-full divide-y divide-gray-200 dark:divide-gray-800">
            <thead class="bg-gray-50 dark:bg-white/[0.02]">
              <tr>
                <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.product') }}</th>
                <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.quantity') }}</th>
                <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.price') }}</th>
                <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.amount') }}</th>
                <th class="px-5 py-3 text-left text-theme-xs font-medium text-gray-500 dark:text-gray-400">{{ t('common.bonus') }}</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-gray-100 dark:divide-gray-800">
              <tr v-if="detailItemGroups.paid.length && detailItemGroups.bonus.length">
                <td colspan="5" class="bg-gray-50 px-5 py-2 text-theme-xs font-semibold uppercase tracking-wide text-gray-500 dark:bg-white/[0.03] dark:text-gray-400">
                  {{ t('orders.paidProducts') }}
                </td>
              </tr>
              <tr v-for="(item, i) in detailItemGroups.paid" :key="`paid-${item.id ?? i}`">
                <td class="px-5 py-3 text-theme-sm text-gray-700 dark:text-gray-300">{{ item.productName || item.productId }}</td>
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
              <tr v-if="!(detail.items && detail.items.length)">
                <td colspan="5" class="px-5 py-4 text-center text-theme-sm text-gray-500 dark:text-gray-400">
                  {{ t('orders.noProducts') }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <h3 class="mb-2 mt-4 text-theme-sm font-semibold text-gray-800 dark:text-white/90">{{ t('orders.deliveryNotes') }}</h3>
        <div v-if="!detailNotes.length" class="text-theme-sm text-gray-500 dark:text-gray-400">
          {{ t('orders.noDeliveryNotes') }}
        </div>
        <div v-else class="space-y-3">
          <div
            v-for="(note, idx) in detailNotes"
            :key="idx"
            class="rounded-xl border border-gray-200 p-4 dark:border-gray-800"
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
                class="max-h-80 w-full rounded-lg object-contain bg-gray-50 dark:bg-white/[0.03]"
              />
            </a>
          </div>
        </div>
      </template>
    </AppModal>

    <AppModal
      :open="commentsOpen"
      :title="`${t('common.comment')} #${commentsOrderId || ''}`"
      @close="commentsOpen = false"
    >
      <div v-if="commentsLoading" class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('common.loading') }}</div>
      <div
        v-else-if="commentsError"
        class="mb-3 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600"
      >
        {{ commentsError }}
      </div>
      <div v-else-if="!comments.length" class="text-theme-sm text-gray-500 dark:text-gray-400">
        {{ t('common.empty') }}
      </div>
      <div v-else class="space-y-4">
        <div
          v-for="(c, idx) in comments"
          :key="idx"
          class="rounded-xl border border-gray-200 p-4 dark:border-gray-800"
        >
          <p class="text-theme-xs text-gray-400">{{ c.createdAt ? dateTime(c.createdAt) : t('common.empty') }}</p>
          <p class="mt-2 text-theme-sm text-gray-800 dark:text-gray-200">
            {{ c.comment || t('common.empty') }}
          </p>
          <a
            v-if="fileUrl(c.image)"
            :href="fileUrl(c.image)"
            target="_blank"
            rel="noopener"
            class="mt-3 block"
          >
            <img
              :src="fileUrl(c.image)"
              :alt="t('common.photo')"
              class="max-h-80 w-full rounded-lg object-contain bg-gray-50 dark:bg-white/[0.03]"
            />
          </a>
        </div>
      </div>
    </AppModal>

    <AppModal :open="excelOpen" :title="t('orders.exportExcel')" size="lg" @close="excelOpen = false">
      <p class="mb-4 text-theme-sm text-gray-500 dark:text-gray-400">{{ t('orders.exportHint') }}</p>
      <div class="mb-4 space-y-3">
        <div class="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <AppMultiSelect
            v-model="excelCourierIds"
            :label="t('common.courier')"
            :options="excelCourierOptions"
            :placeholder="t('orders.exportPickCourier')"
            :all-label="t('common.all')"
            all-means-every
          />
          <AppMultiSelect
            v-model="excelStatuses"
            :label="t('common.status')"
            :options="statusFilterOptions"
            :placeholder="t('common.all')"
            :all-label="t('common.all')"
          />
          <AppMultiSelect
            v-model="excelCategoryIds"
            :label="t('common.category')"
            :options="excelCategoryOptions"
            :placeholder="t('common.all')"
            :all-label="t('common.all')"
          />
          <AppMultiSelect
            v-model="excelRegionIds"
            :label="t('locations.region')"
            :options="excelRegionOptions"
            :placeholder="t('common.all')"
            :all-label="t('common.all')"
          />
        </div>
        <div class="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <AppMultiSelect
            v-model="excelDistrictIds"
            :label="t('locations.place')"
            :options="excelDistrictOptions"
            :placeholder="t('common.all')"
            :all-label="t('common.all')"
          />
          <AppInput v-model="excelFromDate" :label="t('common.from')" type="date" />
          <AppInput v-model="excelToDate" :label="t('common.to')" type="date" />
        </div>
        <div v-if="excelSelectedChips.length" class="flex flex-wrap gap-2">
          <button
            v-for="chip in excelSelectedChips"
            :key="chip.key"
            type="button"
            class="inline-flex items-center gap-1.5 rounded-full border border-gray-200 bg-gray-50 px-2.5 py-1 text-theme-xs text-gray-700 hover:bg-gray-100 dark:border-gray-700 dark:bg-white/5 dark:text-gray-300 dark:hover:bg-white/10"
            @click="chip.clear()"
          >
            <span>{{ chip.label }}</span>
            <span class="text-gray-400">✕</span>
          </button>
        </div>
      </div>

      <div
        v-if="excelError"
        class="mb-3 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
      >
        {{ excelError }}
      </div>

      <div
        v-if="!excelCourierIds.length"
        class="flex min-h-[min(42vh,360px)] items-center justify-center rounded-xl border border-dashed border-gray-200 px-4 py-10 text-center text-theme-sm text-gray-500 dark:border-gray-800 dark:text-gray-400"
      >
        {{ t('orders.printPickCourier') }}
      </div>
      <div
        v-else-if="excelLoading"
        class="flex min-h-[min(42vh,360px)] flex-col items-center justify-center gap-3 rounded-xl border border-gray-200 dark:border-gray-800"
      >
        <span class="size-8 animate-spin rounded-full border-2 border-gray-200 border-t-brand-500 dark:border-gray-700 dark:border-t-brand-400" />
        <span class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('common.loading') }}</span>
      </div>
      <p v-else-if="!excelOrders.length" class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('orders.exportNone') }}</p>
      <Transition v-else appear name="print-list">
        <div :key="excelCourierIds.join('-')" class="overflow-hidden rounded-xl border border-gray-200 dark:border-gray-800">
          <div class="flex items-center justify-between border-b border-gray-200 px-4 py-3 text-theme-sm font-medium text-gray-700 dark:border-gray-800 dark:text-gray-300">
            <span>{{ t('orders.exportOrdersTitle') }}</span>
            <span class="text-theme-xs font-normal text-gray-500">{{ t('orders.exportOrdersCount', { count: excelOrders.length }) }}</span>
          </div>
          <ul class="max-h-[min(52vh,520px)] divide-y divide-gray-100 overflow-y-auto dark:divide-gray-800">
            <li
              v-for="o in excelOrders"
              :key="o.id"
              class="flex items-start gap-3 px-4 py-3 text-theme-sm text-gray-700 dark:text-gray-300"
            >
              <span class="min-w-0 flex-1">
                <span class="block font-medium text-gray-800 dark:text-white/90">#{{ o.id }} · {{ o.customerName || t('common.empty') }}</span>
                <span class="block text-theme-xs text-gray-500">
                  {{ enumLabel('orderStatus', o.orderStatus) }}
                  · {{ o.customerPhone || t('common.empty') }}
                  · {{ o.districtName || t('common.empty') }}
                  · {{ o.courierName || t('common.empty') }}
                </span>
              </span>
              <span class="shrink-0">{{ money(o.totalSum) }}</span>
            </li>
          </ul>
        </div>
      </Transition>

      <div class="mt-4 flex justify-end gap-2">
        <AppButton variant="secondary" @click="excelOpen = false">{{ t('common.cancel') }}</AppButton>
        <AppButton
          variant="success"
          :loading="exporting"
          :disabled="!canDownloadExcel"
          @click="exportExcel"
        >
          <AppIcon v-if="!exporting" name="download" class="size-4.5" />
          {{ t('orders.exportExcel') }}
        </AppButton>
      </div>
    </AppModal>

    <AppModal :open="printOpen" :title="t('orders.printChecks')" size="lg" @close="printOpen = false">
      <p class="mb-4 text-theme-sm text-gray-500 dark:text-gray-400">{{ t('orders.printHint') }}</p>
      <div class="mb-4 space-y-3">
        <div class="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <AppSelect v-model="printCourierId" :label="t('common.courier')">
            <option value="">{{ t('common.all') }}</option>
            <option v-for="c in couriers" :key="c.id" :value="String(c.id)">{{ c.fullName }}</option>
          </AppSelect>
          <AppMultiSelect
            v-model="printStatuses"
            :label="t('common.status')"
            :options="statusFilterOptions"
            :placeholder="t('common.all')"
            :all-label="t('common.all')"
          />
          <AppMultiSelect
            v-model="printRegionIds"
            :label="t('locations.region')"
            :options="printRegionOptions"
            :placeholder="t('common.all')"
            :all-label="t('common.all')"
          />
        </div>
        <div class="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <AppMultiSelect
            v-model="printDistrictIds"
            :label="t('locations.place')"
            :options="printDistrictOptions"
            :placeholder="t('common.all')"
            :all-label="t('common.all')"
          />
          <AppInput v-model="printFromDate" :label="t('common.from')" type="date" />
          <AppInput v-model="printToDate" :label="t('common.to')" type="date" />
        </div>
      </div>

      <div
        v-if="printError"
        class="mb-3 rounded-xl border border-error-100 bg-error-50 px-4 py-3 text-theme-sm text-error-600 dark:border-error-500/20 dark:bg-error-500/10"
      >
        {{ printError }}
      </div>
      <div
        v-if="!printCourierId"
        class="flex min-h-[min(42vh,360px)] items-center justify-center rounded-xl border border-dashed border-gray-200 px-4 py-10 text-center text-theme-sm text-gray-500 dark:border-gray-800 dark:text-gray-400"
      >
        {{ t('orders.printPickCourier') }}
      </div>
      <div
        v-else-if="printLoading"
        class="flex min-h-[min(42vh,360px)] flex-col items-center justify-center gap-3 rounded-xl border border-gray-200 dark:border-gray-800"
      >
        <span class="size-8 animate-spin rounded-full border-2 border-gray-200 border-t-brand-500 dark:border-gray-700 dark:border-t-brand-400" />
        <span class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('common.loading') }}</span>
      </div>
      <p v-else-if="!printOrders.length" class="text-theme-sm text-gray-500 dark:text-gray-400">{{ t('orders.printNone') }}</p>
      <Transition v-else appear name="print-list">
        <div :key="printCourierId" class="overflow-hidden rounded-xl border border-gray-200 dark:border-gray-800">
          <label class="flex items-center gap-3 border-b border-gray-200 px-4 py-3 text-theme-sm font-medium text-gray-700 dark:border-gray-800 dark:text-gray-300">
            <input
              type="checkbox"
              class="size-4 accent-brand-500"
              :checked="printOrders.every((o) => printSelected.includes(o.id))"
              @change="togglePrintAll"
            />
            {{ t('orders.selectAll') }}
            <span class="ml-auto text-theme-xs font-normal text-gray-500">{{ t('orders.selectedCount', { count: printSelected.length }) }}</span>
          </label>
          <ul class="max-h-[min(52vh,520px)] divide-y divide-gray-100 overflow-y-auto dark:divide-gray-800">
            <li v-for="o in printOrders" :key="o.id">
              <label class="flex cursor-pointer items-start gap-3 px-4 py-3 text-theme-sm text-gray-700 hover:bg-gray-50 dark:text-gray-300 dark:hover:bg-white/5">
                <input
                  type="checkbox"
                  class="mt-0.5 size-4 accent-brand-500"
                  :checked="printSelected.includes(o.id)"
                  @change="togglePrinted(o.id)"
                />
                <span class="min-w-0 flex-1">
                  <span class="block font-medium text-gray-800 dark:text-white/90">#{{ o.id }} · {{ o.customerName || t('common.empty') }}</span>
                  <span class="block text-theme-xs text-gray-500">
                    {{ enumLabel('orderStatus', o.orderStatus) }}
                    · {{ o.customerPhone || t('common.empty') }}
                    · {{ o.districtName || t('common.empty') }}
                    · {{ o.courierName || t('common.empty') }}
                  </span>
                </span>
                <span class="shrink-0">{{ money(o.totalSum) }}</span>
              </label>
            </li>
          </ul>
        </div>
      </Transition>

      <div class="mt-4 flex justify-end gap-2">
        <AppButton variant="secondary" @click="printOpen = false">{{ t('common.cancel') }}</AppButton>
        <AppButton :loading="printBusy" :disabled="!printSelected.length" @click="printChosen">
          {{ t('orders.printChecks') }}
        </AppButton>
      </div>
    </AppModal>
  </div>
</template>

<style scoped>
.print-list-enter-active,
.print-list-appear-active {
  transition: opacity 0.28s ease, transform 0.28s ease;
}
.print-list-enter-from,
.print-list-appear-from {
  opacity: 0;
  transform: translateY(12px);
}
</style>
