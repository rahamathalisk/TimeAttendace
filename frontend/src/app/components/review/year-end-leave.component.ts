import { DecimalPipe } from '@angular/common';
import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { YearEndRow } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { SuccessToastService } from '../../core/services/success-toast.service';

@Component({
  selector: 'app-year-end-leave',
  imports: [FormsModule, DecimalPipe, TranslatePipe],
  templateUrl: './year-end-leave.component.html',
  styleUrl: './review.scss'
})
export class YearEndLeaveComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly dialog = inject(DialogService);
  private readonly language = inject(LanguageService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly error = createErrorToast();
  private readonly success = inject(SuccessToastService);
  readonly current = Number(new Intl.DateTimeFormat('en', {timeZone: 'Asia/Kuwait', year: 'numeric'}).format(new Date()));
  year = this.current;
  readonly query = signal('');
  readonly filter = signal('All');
  readonly busy = signal(false);
  readonly rows = signal<YearEndRow[] | null>(null);
  readonly matches = computed(() => {
    const query = this.query().trim().toLowerCase();
    return (this.rows() ?? []).filter(row => ('#' + row.number + ' ' + row.name).toLowerCase().includes(query));
  });
  readonly groups = computed(() => {
    const all = this.matches();
    return [
      { title: 'All', rows: all },
      { title: 'Differences', rows: all.filter(row => row.difference !== null && row.difference !== 0) },
      { title: 'Awaiting leave decisions', rows: all.filter(row => row.state === 'Awaiting leave decisions') },
      { title: 'No opening yet', rows: all.filter(row => row.opening === null) },
      { title: 'Ready to review', rows: all.filter(row => row.state === 'Ready to review') }
    ];
  });
  readonly visible = computed(() => this.groups().find(group => group.title === this.filter())?.rows ?? []);

  ngOnInit(): void { this.load(); }

  load(): void {
    if (this.busy()) return;
    this.error.clear();
    this.rows.set(null);
    if (!Number.isInteger(this.year) || this.year < 1900 || this.year > this.current) {
      this.error.show('Choose a current or past closing year.');
      return;
    }
    this.busy.set(true);
    this.api.getYearEndReview(this.year).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: rows => { this.rows.set(rows); this.busy.set(false); },
      error: response => {
        this.busy.set(false);
        this.error.show(response.error?.message || 'Could not load year-end balances.');
      }
    });
  }

  async approve(row: YearEndRow): Promise<void> {
    if (this.busy() || row.state !== 'Ready to review' || row.opening == null || !row.difference || !row.automatic) return;
    const reason = signal('');
    const ok = await this.dialog.confirm({
      title: 'Approve difference',
      message: this.language.message('Change the {0} opening for {1} from {2} to {3} days? Only this opening will change.',
        row.year + 1, row.name + ' #' + row.number, row.opening, row.closing),
      comment: { value: reason, required: true }, confirmText: 'Approve difference', variant: 'warning'
    });
    if (!ok || this.busy() || !this.rows()?.includes(row) || this.destroyRef.destroyed) return;
    if (!reason().trim() || reason().length > 350) {
      this.error.show('Enter a review reason of up to 350 characters.');
      return;
    }
    this.busy.set(true);
    this.api.approveYearEnd(row, reason().trim()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.busy.set(false);
        this.success.show('Opening balance reconciled.');
        this.load();
      },
      error: response => {
        this.busy.set(false);
        if (response.status === 409) this.rows.set(null);
        this.error.show(response.error?.message || 'Could not reconcile this opening.');
      }
    });
  }
}
