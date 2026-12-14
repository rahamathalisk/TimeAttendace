import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { TranslatePipe } from '../../core/i18n';
import { AttendanceException } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { createErrorToast } from '../../core/services/error-toast.service';

@Component({
  selector: 'app-attendance-exceptions',
  imports: [FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe, TranslatePipe, RouterLink],
  templateUrl: './attendance-exceptions.component.html',
  styleUrl: './review.scss'
})
export class AttendanceExceptionsComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly error = createErrorToast();
  readonly today = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kuwait', year: 'numeric', month: '2-digit', day: '2-digit'
  }).format(new Date());
  from = this.today.slice(0, 8) + '01';
  to = this.today;
  readonly issues = ['All', 'Pending correction', 'Missing punch', 'Unusual hours', 'Punch during leave',
    'No shift', 'Absent', 'Shortage'];
  readonly query = signal('');
  readonly issue = signal('All');
  readonly loading = signal(false);
  readonly records = signal<AttendanceException[] | null>(null);
  readonly matches = computed(() => {
    const query = this.query().trim().toLowerCase();
    return (this.records() ?? []).filter(row => ('#' + row.number + ' ' + row.name).toLowerCase().includes(query));
  });
  readonly counts = computed(() => this.issues.map(issue => ({
    issue, count: this.matches().filter(row => issue === 'All' || row.issues.includes(issue)).length
  })));
  readonly visible = computed(() => this.matches().filter(row => this.issue() === 'All' || row.issues.includes(this.issue())));

  ngOnInit(): void { this.load(); }

  load(): void {
    if (this.loading()) return;
    this.records.set(null);
    this.error.clear();
    if (!this.from || !this.to || this.from > this.to || this.to > this.today) {
      this.error.show('Choose a valid period ending today or earlier.');
      return;
    }
    this.loading.set(true);
    this.api.getAttendanceExceptions(this.from, this.to).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: rows => { this.records.set(rows); this.loading.set(false); },
      error: response => {
        this.loading.set(false);
        this.error.show(response.error?.message || 'Could not load attendance exceptions.');
      }
    });
  }

  hours(minutes: number | null): string {
    return minutes === null ? '—' : Math.floor(minutes / 60) + ':' + String(minutes % 60).padStart(2, '0');
  }
}
