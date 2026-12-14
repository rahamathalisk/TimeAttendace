import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { Department, TeamCalendar, TeamDay } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { kuwaitToday } from './kuwait-date';

@Component({
  selector: 'app-team-calendar',
  imports: [FormsModule, DdMmYyyyPipe, TranslatePipe],
  templateUrl: './team-calendar.component.html',
  styleUrls: ['./review.scss', './insights.scss', './team-calendar.component.scss']
})
export class TeamCalendarComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly destroy = inject(DestroyRef);
  private readonly dialog = inject(DialogService);
  private readonly error = createErrorToast();
  private readonly success = inject(SuccessToastService);
  readonly auth = inject(AuthService);
  readonly language = inject(LanguageService);
  readonly departments = signal<Department[]>([]);
  readonly busy = signal(false);
  readonly calendar = signal<TeamCalendar | null>(null);
  readonly selected = signal<TeamDay | null>(null);
  readonly today = kuwaitToday();
  readonly weekdays = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
  month = this.today.slice(0, 7);
  department?: number;
  minimum = 1;
  offset = 1;

  ngOnInit(): void {
    if (!this.auth.isFullAdmin()) return this.load();
    this.busy.set(true);
    this.api.getDepartments().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: rows => {
        this.departments.set(rows.filter(d => d.status === 'A'));
        this.department = this.departments()[0]?.deptCode;
        this.busy.set(false);
        if (this.department != null) this.load();
      },
      error: () => this.failed()
    });
  }

  private failed(): void {
    this.busy.set(false);
    this.error.show('Could not load the team calendar. Check the department assignment.');
  }

  load(): void {
    const date = this.selected()?.date;
    this.calendar.set(null);
    this.selected.set(null);
    if (!/^[1-9]\d{3}-(0[1-9]|1[0-2])$/.test(this.month)) return;
    this.busy.set(true);
    this.api.teamCalendar(this.month, this.department).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => {
        this.busy.set(false);
        this.minimum = data.minimum;
        this.offset = new Date(data.days[0].date + 'T00:00:00Z').getUTCDay() + 1;
        this.calendar.set(data);
        this.selected.set(data.days.find(d => d.date === date) ?? data.days.find(d => d.date === this.today)
          ?? data.days.find(d => d.belowMinimum || d.away.length) ?? data.days[0]);
      },
      error: () => this.failed()
    });
  }

  validMinimum(current: number): boolean {
    return Number.isInteger(this.minimum) && this.minimum >= 0 && this.minimum <= 9999 && this.minimum !== current;
  }

  async save(): Promise<void> {
    const team = this.calendar(), minimum = this.minimum;
    if (!team || this.busy() || !this.validMinimum(team.minimum)) return;
    if (!await this.dialog.confirmChange('update', this.language.message('Set minimum staffing for {0} to {1}?', team.name, minimum))
        || this.calendar() !== team || this.busy()) return;
    this.busy.set(true);
    this.api.saveMinimum(team.department, minimum, team.minimum).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: () => { this.success.show('Minimum staffing saved.'); this.load(); },
      error: err => { this.error.show(err.error?.message || 'Could not save the staffing minimum.'); this.load(); }
    });
  }
}
