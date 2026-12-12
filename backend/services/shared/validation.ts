/** Small input validators shared by the services. */

export function isNonEmptyString(value: unknown, max: number): value is string {
  return typeof value === 'string' && value.trim().length > 0 && value.length <= max;
}

export function optionalString(value: unknown, max: number): string | null {
  if (value === undefined || value === null) return '';
  if (typeof value !== 'string' || value.length > max) return null;
  return value;
}

export interface WaypointInput {
  index: number;
  lat: number;
  lng: number;
  label: string;
}

/** Returns normalised waypoints, or null when the list is not a valid route. */
export function parseWaypoints(value: unknown, min = 2, max = 5000): WaypointInput[] | null {
  if (!Array.isArray(value) || value.length < min || value.length > max) return null;
  const result: WaypointInput[] = [];
  for (const [position, raw] of value.entries()) {
    if (!raw || typeof raw !== 'object') return null;
    const point = raw as Record<string, unknown>;
    const lat = Number(point.lat);
    const lng = Number(point.lng);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
    if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null;
    const label = typeof point.label === 'string' ? point.label.slice(0, 120) : '';
    result.push({ index: position, lat, lng, label });
  }
  return result;
}
