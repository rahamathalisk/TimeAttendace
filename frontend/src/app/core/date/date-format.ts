/**
 * Shared DD/MM/YYYY helpers. The app's wire/model format stays ISO
 * (`yyyy-MM-dd`); these only convert for what the user sees and types.
 * Everything here uses local calendar fields — never toISOString(), which
 * converts to UTC and shifts dates back a day in Kuwait (UTC+3).
 */

const pad = (n: number) => String(n).padStart(2, '0');

/** Local-date ISO string (yyyy-MM-dd) for a Date, without any UTC shift. */
export function toLocalIso(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/**
 * Normalises whatever the API/model holds into a Date-free ISO day string:
 * 'yyyy-MM-dd', 'yyyy-MM-ddTHH:mm…', a Date, or an epoch-millis number.
 * Returns '' when the value isn't recognisably a date.
 */
export function anyToIso(value: unknown): string {
  if (value === null || value === undefined || value === '') return '';
  if (value instanceof Date) return isNaN(value.getTime()) ? '' : toLocalIso(value);
  if (typeof value === 'number') {
    const d = new Date(value);
    return isNaN(d.getTime()) ? '' : toLocalIso(d);
  }
  const text = String(value).trim();
  const iso = /^(\d{4})-(\d{2})-(\d{2})/.exec(text);
  if (iso) return `${iso[1]}-${iso[2]}-${iso[3]}`;
  const dmy = parseDisplayToIso(text);
  return dmy ?? '';
}

/** Any supported date value -> 'DD/MM/YYYY' ('' if not a date). */
export function isoToDisplay(value: unknown): string {
  const iso = anyToIso(value);
  if (!iso) return '';
  const [y, m, d] = iso.split('-');
  return `${d}/${m}/${y}`;
}

/** 'DD/MM/YYYY' (also accepts '-' or '.' separators) -> 'yyyy-MM-dd', or null if not a real date. */
export function parseDisplayToIso(text: string): string | null {
  const m = /^(\d{1,2})[\/\-.](\d{1,2})[\/\-.](\d{4})$/.exec(text.trim());
  if (!m) return null;
  const day = Number(m[1]);
  const month = Number(m[2]);
  const year = Number(m[3]);
  const d = new Date(year, month - 1, day);
  if (d.getFullYear() !== year || d.getMonth() !== month - 1 || d.getDate() !== day) return null;
  return `${year}-${pad(month)}-${pad(day)}`;
}
