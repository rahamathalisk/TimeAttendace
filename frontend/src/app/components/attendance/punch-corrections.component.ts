import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { TranslatePipe } from '../../core/i18n';
import { PunchCorrectionDraft, PunchCorrectionRequest } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { createErrorToast } from '../../core/services/error-toast.service';

@Component({
  selector: 'app-punch-corrections',
  imports: [FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe, TranslatePipe],
  templateUrl: './punch-corrections.component.html',
  styleUrl: './punch-corrections.component.scss'
})
export class PunchCorrectionsComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly error = createErrorToast();
  readonly auth = inject(AuthService);
  readonly rows = signal<PunchCorrectionRequest[]>([]);
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly success = signal('');
  readonly queue = signal(false);
  readonly selected = signal<PunchCorrectionRequest | null>(null);
  readonly today = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kuwait', year: 'numeric', month: '2-digit', day: '2-digit'
  }).format(new Date());
  draft: PunchCorrectionDraft = {date: this.today, time: '', direction: 'IN', reason: ''};
  note = '';
  private loadVersion = 0;

  ngOnInit(): void {
    this.setView(this.auth.isAdmin());
  }

  setView(queue: boolean): void {
    if (this.busy()) return;
    this.queue.set(queue);
    this.selected.set(null);
    this.success.set('');
    this.error.clear();
    this.load();
  }

  private load(): void {
    const version = ++this.loadVersion;
    this.loading.set(true);
    this.api.getPunchCorrections(this.queue()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: rows => {
        if (version !== this.loadVersion) return;
        this.rows.set(rows);
        this.loading.set(false);
      },
      error: response => {
        if (version !== this.loadVersion) return;
        this.rows.set([]);
        this.loading.set(false);
        this.error.show(response.error?.message || 'Could not load punch correction requests.');
      }
    });
  }

  submit(): void {
    if (this.busy()) return;
    if (!this.draft.date || !this.draft.time || !this.draft.reason.trim()) {
      this.error.show('Enter the date, time and reason for the missing punch.');
      return;
    }
    this.error.clear();
    this.success.set('');
    this.busy.set(true);
    this.api.requestPunchCorrection(this.draft).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.busy.set(false))
    ).subscribe({
      next: () => {
        this.draft = {...this.draft, time: '', reason: ''};
        this.success.set('Punch correction request submitted.');
        this.load();
      },
      error: response => this.error.show(response.error?.message || 'Could not submit the punch correction request.')
    });
  }

  review(row: PunchCorrectionRequest): void {
    this.selected.set(row);
    this.note = '';
  }

  decide(row: PunchCorrectionRequest, approve: boolean): void {
    if (this.busy()) return;
    if (!approve && !this.note.trim()) {
      this.error.show('Enter a reason for rejecting the request.');
      return;
    }
    this.error.clear();
    this.success.set('');
    this.busy.set(true);
    this.api.decidePunchCorrection(row.id, approve, this.note).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.busy.set(false))
    ).subscribe({
      next: () => {
        this.selected.set(null);
        this.success.set(approve ? 'Punch correction approved.' : 'Punch correction rejected.');
        this.load();
      },
      error: response => this.error.show(response.error?.message || 'Could not review the punch correction request.')
    });
  }
}
