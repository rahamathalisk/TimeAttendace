import { createErrorToast } from '../../core/services/error-toast.service';
﻿import { LanguageService, TranslatePipe } from '../../core/i18n';
import { Component, OnInit, computed, signal, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { ApiService, Holiday } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import { SummaryChartComponent, countBars } from '../summary-chart/summary-chart.component';

@Component({
  selector: 'app-holiday-master',
  standalone: true,
  imports: [TranslatePipe, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe, SummaryChartComponent],
  template: `
    <div class="page-header page-artwork page-artwork--holiday"><h1 class="page-title">{{ &quot;Holiday Master&quot; | tr }}</h1></div>
    @if (success()) { <p class="alert alert-success" role="status">{{ (success()) | tr }}</p> }
    <section class="card">
      <div class="card-header"><h2 class="card-title">{{ (editing() ? 'Edit Holiday' : 'Add Holiday') | tr }}</h2></div>
      <form class="card-body holiday-form" (ngSubmit)="save()">
        <div>
          <label for="holiday-date">{{ &quot;Date&quot; | tr }}</label>
          <input id="holiday-date" name="date" type="date" [(ngModel)]="draft.date" [disabled]="busy()" required />
        </div>
        <div>
          <label for="holiday-name">{{ &quot;Holiday Name&quot; | tr }}</label>
          <input id="holiday-name" name="name" [(ngModel)]="draft.name" [disabled]="busy()" maxlength="120" required />
        </div>
        <div class="holiday-notes">
          <label for="holiday-notes">{{ &quot;Notes (optional)&quot; | tr }}</label>
          <textarea id="holiday-notes" name="notes" [(ngModel)]="draft.notes" [disabled]="busy()" maxlength="500" rows="2"></textarea>
        </div>
        <div class="wide-field holiday-actions">
          <button type="submit" class="btn btn-primary" [disabled]="busy()">{{ &quot;Save Holiday&quot; | tr }}</button>
          @if (editing()) {
            <button type="button" class="btn btn-secondary" [disabled]="busy()" (click)="clearForm()">{{ &quot;Cancel&quot; | tr }}</button>
          }
        </div>
      </form>
    </section>
    @if (holidayChart().length) {
      <app-summary-chart class="holiday-chart" [title]="&quot;Registered holidays by year&quot; | tr" [bars]="holidayChart()" />
    }
    <section class="card holiday-list">
      <div class="card-header"><h2 class="card-title">{{ &quot;Registered Holidays&quot; | tr }}</h2></div>
      <div class="table-container">
        <table class="table">
          <thead><tr><th>{{ &quot;Date&quot; | tr }}</th><th>{{ &quot;Holiday Name&quot; | tr }}</th><th>{{ &quot;Notes&quot; | tr }}</th><th>{{ &quot;Actions&quot; | tr }}</th></tr></thead>
          <tbody>
            @for (holiday of holidays(); track holiday.date) {
              <tr>
                <td>{{ holiday.date | ddmmyyyy }}</td><td>{{ holiday.name }}</td><td>{{ holiday.notes }}</td>
                <td>
                  <div class="holiday-actions">
                    <button type="button" class="btn btn-secondary btn-sm" [disabled]="busy()" (click)="edit(holiday)">
                      <i class="pi pi-pen-to-square" aria-hidden="true"></i>
                      {{ &quot;Edit&quot; | tr }}
                    </button>
                    <button type="button" class="btn btn-danger btn-sm" [disabled]="busy()" (click)="remove(holiday)">{{ &quot;Remove&quot; | tr }}</button>
                  </div>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="4">{{ (busy() ? 'Loading holidays…' : 'No holidays registered.') | tr }}</td></tr>
            }
          </tbody>
        </table>
      </div>
    </section>
  `,
  styles: [`
    .holiday-form { display: grid; grid-template-columns: minmax(8rem, 12rem) repeat(2, minmax(0, 1fr)); gap: 0.6rem 0.75rem; align-items: start; }
    label { display: block; margin-bottom: 0.35rem; font-weight: 600; }
    .wide-field { grid-column: 1 / -1; }
    .holiday-actions { display: flex; flex-wrap: wrap; gap: 0.5rem; }
    .holiday-chart { margin-bottom: var(--section-gap); }
    @media (max-width: 780px) { .holiday-form { grid-template-columns: minmax(0, 1fr) minmax(0, 2fr); } .holiday-notes { grid-column: 1 / -1; } }
    @media (max-width: 560px) { .holiday-form { grid-template-columns: minmax(0, 1fr); } }
  `]
})
export class HolidayMasterComponent implements OnInit {
  private readonly language = inject(LanguageService);
  readonly holidays = signal<Holiday[]>([]);
  readonly holidayChart = computed(() => {
    const years = Array.from(new Set(this.holidays().map(holiday => holiday.date.slice(0, 4)))).sort().reverse();
    return countBars(this.holidays(), holiday => holiday.date.slice(0, 4),
      years.slice(0, 5).map(year => ({ key: year, label: year })));
  });
  readonly editing = signal<string | null>(null);
  readonly busy = signal(false);
  private readonly error = createErrorToast();
  readonly success = signal('');
  draft: Holiday = { date: '', name: '', notes: '' };

  constructor(private api: ApiService, private dialog: DialogService) {}

  ngOnInit(): void {
    this.load();
  }

  private load(): void {
    this.busy.set(true);
    this.api.getHolidays().subscribe({
      next: holidays => { this.holidays.set(holidays); this.busy.set(false); },
      error: () => this.fail('Could not load holidays.')
    });
  }

  edit(holiday: Holiday): void {
    this.editing.set(holiday.date);
    this.draft = { ...holiday };
    this.error.clear();
    this.success.set('');
  }

  clearForm(): void {
    this.editing.set(null);
    this.draft = { date: '', name: '', notes: '' };
    this.error.clear();
  }

  save(): void {
    if (this.busy()) return;
    this.success.set('');
    this.error.clear();
    if (!this.draft.date || !this.draft.name.trim()) {
      this.fail('Enter the holiday date and name.');
      return;
    }
    this.busy.set(true);
    this.api.saveHoliday(this.draft, this.editing()).subscribe({
      next: () => { this.clearForm(); this.success.set('Holiday saved.'); this.load(); },
      error: err => this.fail(err.error?.message || 'Could not save the holiday.')
    });
  }

  async remove(holiday: Holiday): Promise<void> {
    if (this.busy()) return;
    const confirmed = await this.dialog.confirm({
      title: 'Remove Holiday', message: this.language.message("Remove {0} ({1})?", holiday.name, holiday.date), confirmText: 'Remove'
    });
    if (!confirmed) return;
    this.busy.set(true);
    this.error.clear();
    this.success.set('');
    this.api.removeHoliday(holiday.date).subscribe({
      next: () => {
        if (this.editing() === holiday.date) this.clearForm();
        this.success.set('Holiday removed.');
        this.load();
      },
      error: () => this.fail('Could not remove the holiday.')
    });
  }

  private fail(message: string): void {
    this.error.show(message);
    this.busy.set(false);
  }
}
