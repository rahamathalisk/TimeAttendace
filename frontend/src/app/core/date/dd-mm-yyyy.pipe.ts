import { Pipe, PipeTransform } from '@angular/core';
import { anyToIso, isoToDisplay } from './date-format';

/**
 * Displays a date as DD/MM/YYYY — for raw API values printed straight into a
 * template (e.g. `{{ app.fromDate | ddmmyyyy }}`). If the value also carries a
 * time ('yyyy-MM-ddTHH:mm' or 'yyyy-MM-dd HH:mm'), it is kept as HH:mm.
 * Anything that isn't recognisably a date is shown unchanged.
 */
@Pipe({ name: 'ddmmyyyy', standalone: true })
export class DdMmYyyyPipe implements PipeTransform {
  transform(value: unknown, fallback = ''): string {
    if (value === null || value === undefined || value === '') return fallback;
    if (!anyToIso(value)) return String(value);
    const datePart = isoToDisplay(value);
    if (typeof value === 'string') {
      const time = /^\d{4}-\d{2}-\d{2}[T ](\d{2}:\d{2})/.exec(value.trim());
      if (time) return `${datePart} ${time[1]}`;
    }
    return datePart;
  }
}
