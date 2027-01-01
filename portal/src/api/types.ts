export interface Company {
  id: number
  name: string
  email: string
  passwordSet: boolean
  enabled: boolean
  stockDays: number | null
  createdAt: string
}

export interface CompanyProfile {
  name: string
  email: string
  role: 'ADMIN' | 'MANAGER'
}

export interface Manager {
  id: number
  name: string
  email: string
  phone: string | null
  enabled: boolean
  passwordSet: boolean
}

export interface AuthOptions {
  accountEmailsEnabled: boolean
}

export type StoreStatus = 'ACTIVE' | 'DISABLED'

export interface Store {
  id: number
  name: string
  address: string
  latitude: number
  longitude: number
  shopId: string | null
  manager: { id: number; name: string } | null
  status: StoreStatus
  disabledReason: string | null
  version: number
  locationVersion: number
  productsOutdated: boolean
  hasProducts: boolean
  productsUploadedAt: string | null
  apiKeyCreatedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface StoreApiKey {
  key: string
  createdAt: string
}

export type ProductAvailability = 'IN_STOCK' | 'OLD_STOCK' | 'SOLD_HERE'

export interface StoreProduct {
  name: string
  categoryId: string | null
  categoryName: string | null
  categoryChosen: boolean
  stock: number | null
  availability: ProductAvailability
  updatedAt: string
}

export interface StoreProducts {
  locationVersion: number
  productsUploadedAt: string | null
  products: StoreProduct[]
}

export interface ProductImportResult {
  products: number
  withoutCategory: string[]
}

export type ProductRowProblem =
  | 'INVALID_NAME'
  | 'DUPLICATE_NAME'
  | 'UNKNOWN_CATEGORY'
  | 'INVALID_STOCK'
  | 'TOO_MANY_VALUES'

export interface ProductFileError {
  errorCount: number
  rows: { row: number; problem: ProductRowProblem; value: string }[]
}

export interface CompanyStore {
  companyId: number
  companyName: string
  companyEnabled: boolean
  store: Store
}

export interface AppSettings {
  highStockHours: number
}

export interface MapShop {
  shopId: string
  name: string
  latitude: number
  longitude: number
  distanceMeters: number
}

export interface StorePlace {
  latitude: number
  longitude: number
  exact: boolean
  shopId: string | null
  shopUnclear: boolean
}

export interface AddressPlace {
  latitude: number
  longitude: number
  exact: boolean
  locality: string | null
}

export interface AddressCheck {
  difference: 'NONE' | 'NUMBER' | 'STREET' | 'LOCALITY'
  onMap: string | null
  corrected: string | null
}

export interface Category {
  id: string
  name: string
  parentName: string | null
}

export interface CategoryDispute {
  product: string
  category: Category
  fixed: boolean
  choices: { category: Category; votes: number }[]
}

export interface CategoryVote {
  userId: number
  categoryId: string
}
