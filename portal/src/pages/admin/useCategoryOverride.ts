import { useSession } from '../../session/SessionContext'

export function useCategoryOverride() {
  const { call } = useSession()
  return {
    settle: (product: string, categoryId: string) =>
      call<void>('/admin/product-categories/override', {
        method: 'PUT',
        json: { product, categoryId },
      }),
    leaveToVotes: (product: string) =>
      call<void>(`/admin/product-categories/override?${new URLSearchParams({ product })}`, {
        method: 'DELETE',
      }),
  }
}
