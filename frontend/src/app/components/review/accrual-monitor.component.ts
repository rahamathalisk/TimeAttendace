import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { AccrualPreview } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { kuwaitToday } from './kuwait-date';

@Component({
  selector: 'app-accrual-monitor',
  imports: [DatePipe, DecimalPipe, FormsModule, TranslatePipe],
  templateUrl: './accrual-monitor.component.html',
  styleUrls: ['./review.scss', './insights.scss', './accrual-monitor.component.scss']
})
export class AccrualMonitorComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly destroy = inject(DestroyRef);
  private readonly dialog = inject(DialogService);
  private readonly language = inject(LanguageService);
  private readonly error = createErrorToast();
  private readonly success = inject(SuccessToastService);
  readonly busy = signal(false);
  readonly preview = signal<AccrualPreview | null>(null);
  readonly search = signal('');
  readonly filters = ['All', 'Outstanding', 'Already posted', 'Skipped'];
  readonly filter = signal('All');
  readonly people = computed(() => {
    const q = this.search().trim().replace(/^#/, '').toLowerCase(), filter = this.filter();
    return this.preview()?.people.filter(p =>
      (filter === 'All' || (filter === 'Outstanding' ? p.eligible : filter === 'Already posted' ? p.posted : !p.eligible && !p.posted))
      && (!q || (p.number + ' ' + p.name).toLowerCase().includes(q))) ?? [];
  });
  readonly current = kuwaitToday().slice(0, 7);
  month = inject(ActivatedRoute).snapshot.queryParamMap.get('month') || this.current;

  ngOnInit(): void { this.load(); }

  load(month = this.month): void {
    this.month = month;
    this.preview.set(null);
    if (!month) return;
    if (!/^[1-9]\d{3}-(0[1-9]|1[0-2])$/.test(month) || month > this.current) {
      this.error.show('Choose the current month or a past month.');
      return;
    }
    this.busy.set(true);
    this.api.accrualPreview(month).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => { this.preview.set(data); this.busy.set(false); },
      error: err => { this.busy.set(false); this.error.show(err.error?.message || 'Could not load the accrual preview.'); }
    });
  }

  async post(): Promise<void> {
    const batch = this.preview();
    if (!batch?.outstanding || this.busy()) return;
    const confirmed = await this.dialog.confirm({
      title: 'Run Monthly Leave Accrual', variant: 'warning', confirmText: 'Run Accrual',
      message: this.language.message('Post {0} days for {1} employees for {2}? This includes all outstanding employees, regardless of filters.',
        batch.credit.toFixed(2), batch.outstanding, batch.month)
    });
    if (!confirmed || this.busy() || this.preview() !== batch) return;
    this.busy.set(true);
    this.api.postAccrual(batch.month, batch.token).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: result => {
        this.success.show(this.language.message('Accrual completed for {0} employees.', result.processedEmployees));
        this.load();
      },
      error: err => {
        this.error.show(err.status === 409 ? 'The preview changed. Review the refreshed figures before posting.'
          : 'Could not confirm the posting. Check the run history before retrying.');
        this.load();
      }
    });
  }
}
