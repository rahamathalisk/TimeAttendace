import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { AdminReviewService, downloadSheet, MonthReview } from './admin-review.service';
import { kuwaitToday } from './kuwait-date';

@Component({
  selector:'app-month-signoff',
  imports:[FormsModule,RouterLink,TranslatePipe,DdMmYyyyPipe],
  templateUrl:'./month-signoff.component.html',
  styleUrls:['./review.scss','./insights.scss','./operations.scss']
})
export class MonthSignoffComponent implements OnInit {
  private readonly api = inject(AdminReviewService);
  private readonly destroy = inject(DestroyRef);
  private readonly language = inject(LanguageService);
  private readonly dialog = inject(DialogService);
  private readonly success = inject(SuccessToastService);
  private readonly error = createErrorToast();
  readonly data = signal<MonthReview | null>(null);
  readonly busy = signal(false);
  readonly search = signal('');
  readonly issue = signal('');
  readonly signed = computed(() => this.data()?.signature?.state === 'SIGNED');
  readonly issues = computed(() => [...new Set(this.data()?.exceptions.flatMap(r => r.issues))]);
  readonly limit = signal(50);
  readonly visible = computed(() => {
    const q = this.search().trim().toLowerCase();
    return this.data()?.exceptions.filter(r => ('#'+r.number+' '+r.name).toLowerCase().includes(q)
      && (!this.issue() || r.issues.includes(this.issue()))) ?? [];
  });
  readonly current = kuwaitToday().slice(0,7);
  month = new Date(Date.parse(this.current+'-01T00:00:00Z')-86400000).toISOString().slice(0,7);
  reason = '';
  reviewed = false;

  ngOnInit(): void { this.load(); }
  hours(m: number): string {
    const arabic = this.language.language() === 'ar';
    return Math.floor(m / 60) + (arabic ? ' س ' : ' h ') + String(m % 60).padStart(2, '0') + (arabic ? ' د' : ' min');
  }

  load(): void {
    this.data.set(null);
    this.reason = '';
    this.reviewed = false;
    this.limit.set(50);
    this.issue.set('');
    this.search.set('');
    if (!this.month || this.month > this.current) return;
    this.busy.set(true);
    this.api.month(this.month).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => { this.data.set(data); this.busy.set(false); },
      error: err => { this.busy.set(false); this.error.show(err.error?.message || 'Failed to load attendance.'); }
    });
  }

  async decide(): Promise<void> {
    const data = this.data(), reopen = this.signed(), reason = this.reason.trim();
    if (!data || this.busy() || !reason || (!reopen && (!data.complete || !data.employees || data.pending || !this.reviewed))) return;
    const confirm = await this.dialog.confirm({
      title:reopen?'Reopen month':'Sign off month', variant:'warning',confirmText:reopen?'Reopen':'Approve',
      message:reopen ? this.language.message('Reopen {0} and withdraw its signed export?',data.month)
        : this.language.message('Approve {0} for all {1} employees, including every exception?',data.month,data.employees)
    });
    if (!confirm || this.busy() || data!==this.data()) return;
    this.busy.set(true);
    this.api.decide(data,reopen?'REOPEN':'SIGN',this.reviewed,reason).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: () => { this.success.show(reopen?'Month reopened.':'Month signed off.'); this.load(); },
      error: err => { this.error.show(err.error?.message || 'Refresh the review and try again.'); this.load(); }
    });
  }

  export(): void {
    const data = this.data(), ref = data?.signature?.reference;
    if (!data || data.changed || !this.signed() || !ref) return;
    this.busy.set(true);
    this.api.export(data.month,ref,this.language.language()).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: blob => { downloadSheet(blob,ref); this.busy.set(false); },
      error: () => { this.error.show('Signed export unavailable. Review the current month data.'); this.load(); }
    });
  }
}
