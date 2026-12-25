export type Role = 'ADMIN' | 'OPERATOR' | 'COURIER' | 'VIEWER'
export type Status = 'ACTIVE' | 'INACTIVE' | 'BLOCKED' | 'DELETED' | string
export type OrderStatus =
  | 'NEW'
  | 'CONFIRMED'
  | 'PROCESSING'
  | 'SHIPPED'
  | 'PENDING'
  | 'DELIVERED'
  | 'CANCELLED'
  | 'DELETED'
  | string
export type PaymentType = 'CASH' | 'CARD' | string
export type Gender = 'MALE' | 'FEMALE' | 'NOT_SELECTED' | string
export type CustomerType = 'B2C' | 'B2B' | string
export type UnitType = 'PCS' | 'BOX' | 'KG' | string

export interface ApiResponse<T> {
  success: boolean
  data: T
  meta?: {
    page: number
    size: number
    totalElements: number
    totalPages: number
  }
  error?: {
    code: string
    message: string
  }
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  userId: number
  username: string
  fullName: string
  avatar?: string
  role: Role
}

export interface MeResponse {
  id: number
  username: string
  fullName: string
  personalPhone?: string
  workPhone?: string
  avatar?: string
  role: Role
  status: string
}

export interface UserResponse {
  id: number
  fullName: string
  username: string
  personalPhone?: string
  workPhone?: string
  avatar?: string
  role: Role
  status: Status
}

export interface UserDto {
  fullName: string
  username: string
  password?: string
  personalPhone?: string
  workPhone?: string
  avatar?: string
  role: Role
}

export interface UserStatResponse {
  adminCount?: number
  operatorCount?: number
  courierCount?: number
}

export interface OrderStatResponse {
  clientsCount?: number
  ordersCount?: number
  deliveredOrdersCount?: number
  cancelledOrdersCount?: number
  dailyDeliveredOrdersTotalSum?: number
  monthlyDeliveredOrdersTotalSum?: number
  deliveredOrdersTotalSum?: number
  cancelledOrdersTotalSum?: number
}

export interface DailyStatDTO {
  date?: string
  ordersCount?: number
  deliveredCount?: number
  cancelledCount?: number
  deliveredSum?: number
  cancelledSum?: number
  deliveredBonusSum?: number
}

export interface OrderResponse {
  id: number
  orderNumber?: string
  customerName?: string
  address?: string
  customerPhone?: string
  totalSum?: number
  totalBonusSum?: number
  orderStatus?: OrderStatus
  createdAt?: string
  updatedAt?: string
  courierName?: string
  paymentType?: PaymentType
  regionName?: string
  districtName?: string
}

export interface CourierMonthStat {
  courierId?: number
  courierName?: string
  allOrders?: number
  deliveredOrders?: number
  shippedOrders?: number
  cancelledOrders?: number
  deliveredTotalSum?: number
  cancelledTotalSum?: number
  bonusQuantity?: number
  bonusTotalSum?: number
}

export interface CourierStatsResponse {
  totalOrders?: number
  deliveredCount?: number
  shippedCount?: number
  canceledCount?: number
  pendingCount?: number
  cashTotal?: number
  cardTotal?: number
  totalSum?: number
  shippedSum?: number
  cancelledSum?: number
  bonusSum?: number
}

export interface OrderItemResponse {
  id?: number
  productId?: number
  productName?: string
  quantity?: number
  price?: number
  totalSum?: number
  isBonus?: boolean
  type?: string
  storeQuantity?: number
}

export interface OrderDetailResponse {
  orderId: number
  fullName?: string
  phone?: string
  orderNumber?: string
  createdDate?: string
  address?: string
  regionName?: string
  districtName?: string
  house?: string
  entrance?: string
  apartment?: string
  floor?: string
  orientation?: string
  status?: OrderStatus
  totalAmount?: number
  courier?: UserResponse
  items?: OrderItemResponse[]
}

export interface OrderItemDTO {
  productId: number
  quantity: number
  productCost?: number
  isBonus?: boolean
}

export interface OrderDTO {
  customerId?: number
  fullName?: string
  phone?: string
  address?: string
  regionId?: number
  districtId?: number
  home?: string
  entrance?: string
  apartment?: string
  floor?: string
  orientations?: string
  paymentType?: PaymentType
  courierId?: number
  items: OrderItemDTO[]
}

export interface CustomerResponse {
  id: number
  fullName: string
  phone: string
  birthDate?: string
  description?: string
  gender?: Gender
  type?: CustomerType
  status?: Status
  createdAt?: string
  lastAddress?: string | null
}

export type CustomerSalesSegment = 'ORDERED' | 'NONE' | 'CANCELLED'

export interface CustomerSalesSummary {
  totalCustomers?: number
  activeBase?: number
  noOrders?: number
}

export interface CustomerSalesRow {
  id: number
  fullName?: string
  phone?: string
  orderCount?: number
  cancelledCount?: number
  deliveredCount?: number
  orderSum?: number
}

export interface CustomerStatsResponse extends CustomerResponse {
  orderCount: number
  orderSum: number
  avgCheck: number
}

export interface CustomerDTO {
  fullName: string
  phone: string
  birthDate?: string
  description?: string
  gender?: Gender
  type?: CustomerType
}

export interface AddressDTO {
  fullAddress: string
  home?: string
  entrance?: string
  apartment?: string
  floor?: string
  orientation?: string
  latitude?: number
  longitude?: number
}

export interface AddressResponse {
  id: number
  fullAddress?: string
  home?: string
  entrance?: string
  apartment?: string
  floor?: string
  orientation?: string
  latitude?: number
  longitude?: number
  status?: Status
}

export interface CategoryResponse {
  id: number
  name: string
  description?: string
  subcategoryCount?: number
  status?: Status
}

export interface CategoryDTO {
  id?: number
  name: string
  description?: string
}

export interface SubCategoryResponse {
  id: number
  name: string
  description?: string
  status?: Status
}

export interface SubCategoryDTO {
  id?: number
  name: string
  description?: string
  categoryId?: number
}

export interface ProductResponse {
  id: number
  name: string
  price?: number
  priceCost?: number
  categoryResponse?: CategoryResponse
  subCategoryId?: number
  sortNumber?: number
  includeInExcel?: boolean
  status?: Status
  description?: string
  photo?: string
  unitType?: UnitType
  storeQuantity?: number
}

export interface StoreResponse {
  storeId: number
  productName?: string
  productPrice?: number
  productPriceCost?: number
  productUnitType?: UnitType
  storeQuantity?: number
  storeTotalAmount?: number
  storeDateOfArrival?: string
  storeStatus?: Status
}

export interface StockReportResponse {
  productId: number
  productName?: string
  unitType?: UnitType
  storeQuantity: number
  courierQuantity: number
  ordersQuantity: number
  totalQuantity: number
}

export interface StoreDTO {
  quantity: number
  dateOfArrival?: string
  comment?: string
}

export interface StoreStatisticsResponse {
  totalProducts?: number
  totalQuantity?: number
  totalCostSum?: number
  todayAddedQuantity?: number
  [key: string]: unknown
}

export interface StoreHistoryResponse {
  id?: number
  productName?: string
  quantity?: number
  priceCost?: number
  totalAmount?: number
  dateOfArrival?: string
  comment?: string
  status?: Status
  createdAt?: string
  [key: string]: unknown
}

export interface CourierStockResponse {
  id: number
  productId: number
  productName?: string
  /** Free quantity on the courier, already excluding items held by active orders. */
  quantity?: number
  productPrice?: number
  totalAmount?: number
  unitType?: UnitType
  inOrders?: number
  inOrdersCount?: number
  /** Free quantity + quantity currently held by active orders. */
  totalQuantity?: number
}

export interface CourierStockDTO {
  courierId: number
  items: { productId: number; quantity: number }[]
}

export interface ReturnDTO {
  courierId: number
  productId: number
  quantity: number
}

export type StockActionType = 'INCOME' | 'OUTCOME' | 'SALE' | 'RETURN'

export interface CourierStockHistoryResponse {
  id?: number
  courierId?: number
  courierName?: string
  productName?: string
  beforeQuantity?: number
  changeQuantity?: number
  afterQuantity?: number
  productPrice?: number
  totalAmount?: number
  unitType?: UnitType
  actionType?: StockActionType
  comment?: string
  createdAt?: string
  [key: string]: unknown
}

export type CashRegisterStatus = 'ON_COURIER' | 'ON_ADMIN'

export interface CashRegisterResponse {
  id: number
  courierId?: number
  courierName?: string
  orderId?: number
  orderTotalSum?: number
  registerStatus?: CashRegisterStatus
  createdAt?: string
  dateTime?: string
  comment?: string
}

export interface CourierCashRow {
  courierId: number
  courierName?: string
  onCourierSum: number
  onCourierCount: number
  oldestOnCourierAt?: string
  handedSum: number
  handedCount: number
  lastHandedAt?: string
}

export interface CashSummaryResponse {
  onCourierSum: number
  onCourierCount: number
  handedSum: number
  handedCount: number
  couriers: CourierCashRow[]
}

/** Davrdagi yetkazilgan buyurtmalar: collected = handed + onCourier */
export interface CourierPeriodCash {
  collectedSum: number
  handedSum: number
  onCourierSum: number
}

export interface DailyCashDTO {
  date?: string
  total?: number
  totalSum?: number
  ordersCount?: number
  [key: string]: unknown
}

export type InventoryScope = 'WAREHOUSE' | 'COURIER' | 'FULL'
export type InventoryStatus = 'COUNTING' | 'REVIEW' | 'APPROVED' | 'CANCELLED'
export type InventoryLocation = 'WAREHOUSE' | 'COURIER'

export interface InventoryLineResponse {
  id: number
  location: InventoryLocation
  courierId?: number
  courierName?: string
  productId: number
  productName?: string
  unitType?: string
  systemQty?: number | null
  reservedQty?: number | null
  freeQty?: number | null
  countedQty?: number | null
  recountQty?: number | null
  finalQty?: number | null
  variance?: number | null
  unitPrice?: number | null
  varianceAmount?: number | null
  reason?: string | null
  countedAt?: string | null
  mismatch?: boolean
}

export interface InventorySessionResponse {
  id: number
  scope: InventoryScope
  courierId?: number
  courierName?: string
  status: InventoryStatus
  comment?: string
  createdByName?: string
  approvedByName?: string
  createdAt?: string
  snapshotAt?: string
  submittedAt?: string
  approvedAt?: string
  cancelledAt?: string
  lineCount: number
  countedCount: number
  mismatchCount: number
  shortageQty?: number
  surplusQty?: number
  shortageAmount?: number
  surplusAmount?: number
  blind?: boolean
  lines?: InventoryLineResponse[]
}

export interface SaleLogResponse {
  id?: number
  orderId?: number
  categoryId?: number
  categoryName?: string
  customerName?: string
  customerPhone?: string
  customerAddress?: string
  productName?: string
  productPriceCost?: number
  quantity?: number
  totalSum?: number
  isBonus?: boolean
  createdAt?: string
  updatedAt?: string
  [key: string]: unknown
}

export interface AuditLogResponse {
  id: number
  userId?: number
  username?: string
  fullName?: string
  role?: string
  httpMethod?: string
  endpoint?: string
  queryString?: string
  ipAddress?: string
  userAgent?: string
  statusCode?: number
  durationMs?: number
  success?: boolean
  action?: string
  requestBody?: string
  errorMessage?: string
  sessionId?: string
  deviceId?: string
  oldValue?: string
  newValue?: string
  createdAt?: string
}
