import type { Store } from '../api/types'

const OSM_SHOP = /^osm:(node|way|relation):(\d+)$/

export function MapLinks({ store }: { store: Store }) {
  const { latitude, longitude, shopId } = store
  const [, kind, id] = shopId?.match(OSM_SHOP) ?? []
  return (
    <p className="row">
      <a
        href={`https://www.openstreetmap.org/?mlat=${latitude}&mlon=${longitude}#map=18/${latitude}/${longitude}`}
        target="_blank"
        rel="noreferrer"
      >
        Vezi pe hartă
      </a>
      {id && (
        <a href={`https://www.openstreetmap.org/${kind}/${id}`} target="_blank" rel="noreferrer">
          Magazinul din OpenStreetMap
        </a>
      )}
      {shopId ? !id && <span>{shopId}</span> : <span>Nelegat de un magazin de pe hartă</span>}
    </p>
  )
}
