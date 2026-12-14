import { TranslatePipe } from './core/i18n';
import { afterRenderEffect, Component, ElementRef, signal, HostListener, inject, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { NavigationStart, Router, RouterOutlet } from '@angular/router';
import { anyToIso, isoToDisplay } from './core/date/date-format';
import { DialogService } from './core/services/dialog.service';
import { NotificationToastsComponent } from './core/notification-toasts.component';
import { RequiredFieldFeedback } from './core/services/required-field-feedback.service';

export interface CalendarDayCell {
  date: Date;
  dayNumber: number;
  isCurrentMonth: boolean;
  isToday: boolean;
  isSelected: boolean;
  isWeekend: boolean;
  isoString: string;
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, TranslatePipe, NotificationToastsComponent],
  templateUrl: './app.html',
  styleUrl: './app.scss'
})
export class App {
  protected readonly title = signal('frontend');
  readonly dialogService = inject(DialogService);
  private readonly appDialog = viewChild<ElementRef<HTMLElement>>('appDialog');
  private dialogTrigger: HTMLElement | null = null;

  constructor() {
    inject(RequiredFieldFeedback);
    inject(Router).events.pipe(takeUntilDestroyed()).subscribe(event => {
      if (event instanceof NavigationStart) this.dialogService.cancel();
    });
    afterRenderEffect(() => {
      const dialog = this.appDialog()?.nativeElement;
      if (dialog) {
        this.dialogTrigger ??= document.activeElement instanceof HTMLElement ? document.activeElement : null;
        dialog.querySelector<HTMLElement>('textarea')?.focus();
        if (!dialog.contains(document.activeElement)) dialog.querySelector<HTMLElement>('.btn-cancel, .btn-confirm')?.focus();
      } else {
        if (this.dialogTrigger?.isConnected) this.dialogTrigger.focus();
        this.dialogTrigger = null;
      }
    });
  }

  // Custom Styled Calendar Popover State
  calendarOpen = signal<boolean>(false);
  pickerMode = signal<'days' | 'months'>('days');
  popoverTop = signal<number>(0);
  popoverLeft = signal<number>(0);

  viewYear = signal<number>(new Date().getFullYear());
  viewMonth = signal<number>(new Date().getMonth()); // 0 - 11
  selectedIso = signal<string>('');

  private activeInput: HTMLInputElement | null = null;

  readonly weekDays = ['Su', 'Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa'];
  readonly monthNames = [
    'January', 'February', 'March', 'April', 'May', 'June',
    'July', 'August', 'September', 'October', 'November', 'December'
  ];
  readonly monthShortNames = [
    'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun',
    'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'
  ];

  @HostListener('document:mousedown', ['$event'])
  onDocumentMouseDown(event: MouseEvent): void {
    const target = event.target as HTMLElement | null;
    if (!target) return;

    // Check if clicked inside the custom calendar popover
    if (target.closest('.custom-calendar-popover')) {
      return;
    }

    // Check if clicked on a date input — a native input[type="date"], or one the
    // DD/MM/YYYY directive converted to a text box (marked data-ddmmyyyy).
    if (target.tagName === 'INPUT'
        && ((target as HTMLInputElement).type === 'date' || target.hasAttribute('data-ddmmyyyy'))) {
      const inputEl = target as HTMLInputElement;
      if (inputEl.disabled || inputEl.readOnly) {
        return;
      }
      // Prevent native browser date picker popup from opening
      event.preventDefault();
      inputEl.focus({ preventScroll: true });
      this.openCalendarForInput(inputEl);
      return;
    }

    // Clicked outside -> close calendar
    if (this.calendarOpen()) {
      this.closeCalendar();
    }
  }

  @HostListener('document:keydown', ['$event'])
  onDocumentKeyDown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      if (this.dialogService.activeDialog()) {
        event.preventDefault();
        this.dialogService.cancel();
      } else if (this.calendarOpen()) {
        this.closeCalendar();
      }
      return;
    }

    const dialog = this.appDialog()?.nativeElement;
    if (!dialog || event.key !== 'Tab') return;
    const buttons = Array.from(dialog.querySelectorAll<HTMLElement>('button:not(:disabled), textarea:not(:disabled)'));
    const first = buttons[0];
    const last = buttons.at(-1);
    const focused = document.activeElement;
    if (!dialog.contains(focused) || (event.shiftKey ? focused === first : focused === last)) {
      event.preventDefault();
      (event.shiftKey ? last : first)?.focus();
    }
  }

  @HostListener('window:scroll')
  @HostListener('window:resize')
  onViewportChange(): void {
    if (this.calendarOpen() && this.activeInput) {
      this.updatePopoverPosition(this.activeInput);
    }
  }

  private openCalendarForInput(inputEl: HTMLInputElement): void {
    this.activeInput = inputEl;
    this.pickerMode.set('days');

    // DD/MM/YYYY for directive-converted inputs, YYYY-MM-DD for a native one.
    const currentVal = anyToIso(inputEl.value);
    this.selectedIso.set(currentVal);

    let initialDate = new Date();
    if (currentVal && /^\d{4}-\d{2}-\d{2}$/.test(currentVal)) {
      const [y, m, d] = currentVal.split('-').map(Number);
      initialDate = new Date(y, m - 1, d);
    }

    this.viewYear.set(initialDate.getFullYear());
    this.viewMonth.set(initialDate.getMonth());
    this.updatePopoverPosition(inputEl);
    this.calendarOpen.set(true);
  }

  private updatePopoverPosition(inputEl: HTMLInputElement): void {
    const rect = inputEl.getBoundingClientRect();
    const popoverHeight = 350;
    const popoverWidth = 296;
    const viewportHeight = window.innerHeight;
    const viewportWidth = window.innerWidth;

    let top = rect.bottom + 6;
    if (top + popoverHeight > viewportHeight && rect.top > popoverHeight + 12) {
      top = rect.top - popoverHeight - 6;
    }

    let left = rect.left;
    if (left + popoverWidth > viewportWidth - 12) {
      left = Math.max(12, viewportWidth - popoverWidth - 12);
    }

    this.popoverTop.set(top);
    this.popoverLeft.set(left);
  }

  closeCalendar(): void {
    this.calendarOpen.set(false);
    this.pickerMode.set('days');
    this.activeInput = null;
  }

  togglePickerMode(): void {
    this.pickerMode.set(this.pickerMode() === 'days' ? 'months' : 'days');
  }

  prevMonth(): void {
    if (this.pickerMode() === 'months') {
      this.viewYear.set(this.viewYear() - 1);
      return;
    }
    let m = this.viewMonth() - 1;
    let y = this.viewYear();
    if (m < 0) {
      m = 11;
      y--;
    }
    this.viewMonth.set(m);
    this.viewYear.set(y);
  }

  nextMonth(): void {
    if (this.pickerMode() === 'months') {
      this.viewYear.set(this.viewYear() + 1);
      return;
    }
    let m = this.viewMonth() + 1;
    let y = this.viewYear();
    if (m > 11) {
      m = 0;
      y++;
    }
    this.viewMonth.set(m);
    this.viewYear.set(y);
  }

  selectMonth(monthIndex: number): void {
    this.viewMonth.set(monthIndex);
    this.pickerMode.set('days');
  }

  getCalendarDays(): CalendarDayCell[] {
    const year = this.viewYear();
    const month = this.viewMonth();
    const firstDayOfMonth = new Date(year, month, 1);
    const startDayOfWeek = firstDayOfMonth.getDay(); // 0 (Sun) to 6 (Sat)

    // Start from the Sunday of the first week
    const startDate = new Date(year, month, 1 - startDayOfMonthOffset(startDayOfWeek));

    const todayIso = this.toIsoDate(new Date());
    const selected = this.selectedIso();

    const cells: CalendarDayCell[] = [];
    for (let i = 0; i < 42; i++) {
      const cellDate = new Date(
        startDate.getFullYear(),
        startDate.getMonth(),
        startDate.getDate() + i
      );
      const iso = this.toIsoDate(cellDate);
      const dow = cellDate.getDay();
      cells.push({
        date: cellDate,
        dayNumber: cellDate.getDate(),
        isCurrentMonth: cellDate.getMonth() === month && cellDate.getFullYear() === year,
        isToday: iso === todayIso,
        isSelected: iso === selected,
        isWeekend: dow === 5 || dow === 6, // Friday & Saturday weekend in Kuwait
        isoString: iso
      });
    }
    return cells;
  }

  selectDay(cell: CalendarDayCell): void {
    this.applyValueToInput(cell.isoString);
    this.closeCalendar();
  }

  selectToday(): void {
    const todayIso = this.toIsoDate(new Date());
    this.applyValueToInput(todayIso);
    this.closeCalendar();
  }

  clearDate(): void {
    this.applyValueToInput('');
    this.closeCalendar();
  }

  private applyValueToInput(isoValue: string): void {
    this.selectedIso.set(isoValue);
    if (!this.activeInput) return;

    this.activeInput.value = this.activeInput.hasAttribute('data-ddmmyyyy') ? isoToDisplay(isoValue) : isoValue;
    this.activeInput.dispatchEvent(new Event('input', { bubbles: true }));
    this.activeInput.dispatchEvent(new Event('change', { bubbles: true }));
  }

  private toIsoDate(d: Date): string {
    const yyyy = d.getFullYear();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}`;
  }
}

function startDayOfMonthOffset(startDayOfWeek: number): number {
  return startDayOfWeek;
}
