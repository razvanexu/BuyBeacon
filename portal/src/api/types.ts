export interface Company {
  id: number
  name: string
  email: string
  enabled: boolean
  stockDays: number | null
  createdAt: string
}

export type StoreStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface Store {
  id: number
  name: string
  address: string
  latitude: number
  longitude: number
  shopId: string | null
  status: StoreStatus
  rejectionReason: string | null
  version: number
  locationVersion: number
  productsOutdated: boolean
  createdAt: string
  updatedAt: string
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
