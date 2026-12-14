import { TranslatePipe } from '../../core/i18n';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { Component, OnInit, signal } from '@angular/core';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { catchError, forkJoin, of } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { LeaveApply, LiveDeptStatus } from '../../core/models/models';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [TranslatePipe, CommonModule, FormsModule, RouterLink, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
  templateUrl: './dashboard.component.html',
  styleUrls: ['./dashboard.component.scss']
})
export class DashboardComponent implements OnInit {
  deptStatuses = signal<(LiveDeptStatus & { presentPercent: number })[]>([]);
  isLoading = signal<boolean>(true);

  readonly pendingLeave = signal<LeaveApply[] | null>(null);
  readonly pendingResumptions = signal<LeaveApply[] | null>(null);
  readonly loadingApprovals = signal(false);
  readonly approvalQueues = [
    { title: 'Pending Leave Requests', rows: this.pendingLeave, resumption: false },
    { title: 'Pending Duty Resumptions', rows: this.pendingResumptions, resumption: true }
  ];

  // Active Date Filter (Defaults to today in local YYYY-MM-DD)
  selectedDate = signal<string>(this.getLocalTodayStr());

  private getLocalTodayStr(): string {
    const d = new Date();
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  // Totals
  totalEmployees = signal<number>(0);
  totalPresent = signal<number>(0);
  totalLeave = signal<number>(0);
  totalAbsent = signal<number>(0);
  overallPresentPercent = signal<number>(0);
  constructor(
    private apiService: ApiService,
    public authService: AuthService
  ) {}

  ngOnInit(): void {
    this.refresh();
  }

  refresh(): void {
    this.loadDeptStatus();
    if (!this.authService.isAdmin() || this.loadingApprovals()) return;

    this.loadingApprovals.set(true);
    forkJoin({
      leave: this.apiService.getPendingApprovals().pipe(catchError(() => of(null))),
      resumptions: this.apiService.getPendingResumptions().pipe(catchError(() => of(null)))
    }).subscribe(({ leave, resumptions }) => {
      this.pendingLeave.set(leave);
      this.pendingResumptions.set(resumptions);
      this.loadingApprovals.set(false);
    });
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
