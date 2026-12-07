import { LanguageService, TranslatePipe } from '../../core/i18n';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { Component, OnInit, signal, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { LiveDeptStatus } from '../../core/models/models';
import { ChartBar, SummaryChartComponent } from '../summary-chart/summary-chart.component';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [TranslatePipe, CommonModule, FormsModule, RouterLink, DdMmYyyyDateInputDirective, SummaryChartComponent],
  templateUrl: './dashboard.component.html',
  styleUrls: ['./dashboard.component.scss']
})
export class DashboardComponent implements OnInit {
  private readonly language = inject(LanguageService);
  deptStatuses = signal<(LiveDeptStatus & { presentPercent: number })[]>([]);
  isLoading = signal<boolean>(true);

  // Active Date Filter (Defaults to today in local YYYY-MM-DD)
  selectedDate = signal<string>(this.getLocalTodayStr());

  private getLocalTodayStr(): string {
    const d = new Date();
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  formattedSelectedDate = computed(() => {
    const val = this.selectedDate();
    if (!val) return '';
    try {
      const parts = val.split('-');
      if (parts.length === 3) {
        const d = new Date(parseInt(parts[0], 10), parseInt(parts[1], 10) - 1, parseInt(parts[2], 10));
        return d.toLocaleDateString(this.language.language() === 'ar' ? 'ar-KW-u-nu-latn' : 'en-GB', { weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric' });
      }
    } catch {}
    return val;
  });

  // Totals
  totalEmployees = signal<number>(0);
  totalPresent = signal<number>(0);
  totalLeave = signal<number>(0);
  totalAbsent = signal<number>(0);
  overallPresentPercent = signal<number>(0);
  readonly attendanceChart = computed<ChartBar[]>(() => [
    { label: 'Present', value: this.totalPresent(), tone: 'teal' },
    { label: 'On leave', value: this.totalLeave(), tone: 'amber' },
    { label: 'Absent', value: this.totalAbsent(), tone: 'rose' }
  ]);

  constructor(
    private apiService: ApiService,
    public authService: AuthService
  ) {}

  ngOnInit(): void {
    this.loadDeptStatus();
  }

  onDateChange(newDate: string): void {
    this.selectedDate.set(newDate);
    this.loadDeptStatus();
  }

  setToday(): void {
    const today = this.getLocalTodayStr();
    this.selectedDate.set(today);
    this.loadDeptStatus();
  }

  loadDeptStatus(): void {
    this.isLoading.set(true);
    this.apiService.getLiveDeptStatus(this.selectedDate()).subscribe({
      next: (data) => {
        this.deptStatuses.set(data.map(department => ({
          ...department,
          presentPercent: this.attendancePercent(department.presentCount, department.totalEmployees)
        })));

        let empTotal = 0;
        let presentTotal = 0;
        let leaveTotal = 0;
        let absentTotal = 0;

        for (const item of data) {
          empTotal += item.totalEmployees || 0;
          presentTotal += item.presentCount || 0;
          leaveTotal += item.onLeaveCount || 0;
          absentTotal += item.absentCount || 0;
        }

        this.totalEmployees.set(empTotal);
        this.totalPresent.set(presentTotal);
        this.totalLeave.set(leaveTotal);
        this.totalAbsent.set(absentTotal);

        this.overallPresentPercent.set(this.attendancePercent(presentTotal, empTotal));

        this.isLoading.set(false);
      },
      error: () => {
        this.isLoading.set(false);
      }
    });
  }

  private attendancePercent(present: number, headcount: number): number {
    return headcount > 0 ? Math.round((present / headcount) * 100) : 0;
  }
}
