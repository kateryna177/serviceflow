/**
 * Demo service zones around the centre of Šiauliai. The prototype has no geocoding service
 * (see the scope of the thesis), so a customer picks a zone and the request gets that zone's point.
 * Offsets of about 0.02 degrees of latitude / 0.035 of longitude are roughly 2 km.
 */
export interface Zone {
  id: string
  name: string
  latitude: number
  longitude: number
}

const CENTER_LAT = 55.9349
const CENTER_LON = 23.3137
const DLAT = 0.02
const DLON = 0.035

export const ZONES: Zone[] = [
  { id: 'CENTER', name: 'Centre', latitude: CENTER_LAT, longitude: CENTER_LON },
  { id: 'N', name: 'North', latitude: CENTER_LAT + DLAT, longitude: CENTER_LON },
  { id: 'NE', name: 'North-east', latitude: CENTER_LAT + DLAT, longitude: CENTER_LON + DLON },
  { id: 'E', name: 'East', latitude: CENTER_LAT, longitude: CENTER_LON + DLON },
  { id: 'SE', name: 'South-east', latitude: CENTER_LAT - DLAT, longitude: CENTER_LON + DLON },
  { id: 'S', name: 'South', latitude: CENTER_LAT - DLAT, longitude: CENTER_LON },
  { id: 'SW', name: 'South-west', latitude: CENTER_LAT - DLAT, longitude: CENTER_LON - DLON },
  { id: 'W', name: 'West', latitude: CENTER_LAT, longitude: CENTER_LON - DLON },
  { id: 'NW', name: 'North-west', latitude: CENTER_LAT + DLAT, longitude: CENTER_LON - DLON },
]
