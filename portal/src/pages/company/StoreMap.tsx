import { circleMarker, layerGroup, type LayerGroup, map as createMap, type Map, tileLayer } from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useEffectEvent, useRef } from 'react'
import type { MapShop } from '../../api/types'
import type { Position } from './position'

const ROMANIA: [number, number] = [45.94, 24.97]
const COUNTRY_ZOOM = 6
const PICK_ZOOM = 16
const ADDRESS_ZOOM = 17
const STREET_ZOOM = 18
const DOUBLE_CLICK_MS = 500

interface StoreMapProps {
  position: Position | null
  center: Position | null
  shops: MapShop[]
  onPick: (position: Position) => void
  onPickShop: (shop: MapShop) => void
}

export function StoreMap({ position, center, shops, onPick, onPickShop }: StoreMapProps) {
  const container = useRef<HTMLDivElement>(null)
  const view = useRef<{ map: Map; pins: LayerGroup } | null>(null)
  const pick = useEffectEvent(onPick)
  const pickShop = useEffectEvent(onPickShop)

  useEffect(() => {
    const map = createMap(container.current!, { doubleClickZoom: false }).setView(ROMANIA, COUNTRY_ZOOM)
    tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution:
        '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map)
    let lastClick = -DOUBLE_CLICK_MS
    map.on('click', ({ latlng, originalEvent }) => {
      const isDoubleClick = originalEvent.timeStamp - lastClick < DOUBLE_CLICK_MS
      lastClick = originalEvent.timeStamp
      if (isDoubleClick) return
      if (map.getZoom() >= PICK_ZOOM) pick({ latitude: latlng.lat, longitude: latlng.lng })
      else map.setView(latlng, Math.min(map.getZoom() + 4, STREET_ZOOM))
    })
    view.current = { map, pins: layerGroup().addTo(map) }
    return () => {
      map.remove()
      view.current = null
    }
  }, [])

  useEffect(() => {
    if (center) view.current!.map.setView([center.latitude, center.longitude], ADDRESS_ZOOM)
  }, [center])

  useEffect(() => {
    if (!position) return
    const { map } = view.current!
    const place: [number, number] = [position.latitude, position.longitude]
    if (map.getZoom() < PICK_ZOOM || !map.getBounds().contains(place)) {
      map.setView(place, STREET_ZOOM)
    }
  }, [position])

  useEffect(() => {
    const { pins } = view.current!
    pins.clearLayers()
    if (position) {
      circleMarker([position.latitude, position.longitude], {
        radius: 14,
        color: '#22272b',
        weight: 3,
        fillColor: '#b8f000',
        fillOpacity: 0.8,
        interactive: false,
      }).addTo(pins)
    }
    for (const shop of shops) {
      const name = document.createElement('span')
      name.textContent = shop.name
      circleMarker([shop.latitude, shop.longitude], {
        radius: 8,
        color: '#22272b',
        weight: 1,
        fillColor: '#f5c400',
        fillOpacity: 1,
        bubblingMouseEvents: false,
      })
        .bindTooltip(name)
        .on('click', () => pickShop(shop))
        .addTo(pins)
    }
  }, [position, shops])

  return <div ref={container} className="map" role="application" aria-label="Harta" />
}
