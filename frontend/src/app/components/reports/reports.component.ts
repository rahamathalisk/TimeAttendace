import { LanguageService, TranslatePipe } from '../../core/i18n';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, DOCUMENT, DestroyRef, OnInit, computed, signal, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Observable, Subscription, finalize, interval, tap } from 'rxjs';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { ChartBar, SummaryChartComponent, countBars } from '../summary-chart/summary-chart.component';
import {
  Department,
  Location,
  DeptLocation,
  Employee,
  Shift,
  AttendanceReport,
  AttendanceReportType,
  AttendanceTransactionItem
} from '../../core/models/models';

const REPORT_REFRESH_MS = 30_000;

@Component({
  selector: 'app-reports',
  standalone: true,
  imports: [TranslatePipe, CommonModule, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe, SummaryChartComponent],
  templateUrl: './reports.component.html',
  styleUrls: ['./reports.component.scss']
})
export class ReportsComponent implements OnInit {
  readonly language = inject(LanguageService);
  readonly today = new Date();
  departments = signal<Department[]>([]);
  locations = signal<Location[]>([]);
  deptLocations = signal<DeptLocation[]>([]);
  employees = signal<Employee[]>([]);
  shifts = signal<Shift[]>([]);
  report = signal<AttendanceReport | null>(null);
  readonly selectedReportEmployeeId = signal<number | null>(null);
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);
  private enquiry?: Subscription;
  transactionResults = signal<AttendanceTransactionItem[]>([]);
  readonly reportChart = computed<ChartBar[]>(() => {
    const total = this.report()?.totals;
    if (!total) return [];
    return [
      { label: 'Scheduled', value: total.scheduled, display: this.hours(total.scheduled), tone: 'slate' },
      { label: 'Attended', value: total.attended, display: this.hours(total.attended), tone: 'teal' },
      { label: 'Late', value: total.late, display: this.hours(total.late), tone: 'amber' },
      { label: 'Authorized', value: total.authorized, display: this.hours(total.authorized), tone: 'blue' },
      { label: 'Shortage', value: total.shortage, display: this.shortageDuration(total.shortage), tone: 'rose' }
    ];
  });
  readonly transactionChart = computed(() => {
    const records = this.transactionResults();
    if (!records.length) return [];
    return countBars(records, row => row.type, Array.from(new Set(records.map(row => row.type)))
      .map(type => ({ key: type, label: type })));
  });
  isLoading = signal<boolean>(false);
  isExporting = signal<boolean>(false);
  private readonly enquiryError = signal('');
  private readonly exportError = signal('');
  readonly errorMessage = computed(() => this.enquiryError() || this.exportError());

  // Filters (Matching legacy time-attendance-enquiry.xhtml & dept-attendace-list.xhtml)
  selectedDeptCode: number | null = null;
  selectedLocCode: number | null = null;
  selectedEmpNo = '';
  selectedJrsrInd = '';
  filterType: AttendanceReportType | 'IO' | 'O' | 'P' = 'DETAIL';
  fromDate: string;
  toDate: string;

  constructor(
    private apiService: ApiService,
    public authService: AuthService
  ) {
    const monthParts = new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Asia/Kuwait',
      year: 'numeric',
      month: '2-digit'
    }).formatToParts(this.today);
    const year = monthParts.find(part => part.type === 'year')!.value;
    const month = monthParts.find(part => part.type === 'month')!.value;
    const lastDay = new Date(Date.UTC(Number(year), Number(month), 0)).getUTCDate();
    this.fromDate = `${year}-${month}-01`;
    this.toDate = `${year}-${month}-${lastDay}`;
  }

  isAdminOrManager(): boolean {
    return this.authService.isAdmin() || this.authService.isManager();
  }

  ngOnInit(): void {
    if (this.authService.isEmployee()) {
      this.selectedEmpNo = this.authService.currentUser()?.empNo || '';
    }
    this.runEnquiry();
    this.loadFilters();
    interval(REPORT_REFRESH_MS).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (this.document.visibilityState === 'visible') this.runEnquiry(true);
    });
  }

  loadFilters(): void {
    if (this.isAdminOrManager()) {
      this.apiService.getDepartments().subscribe(d => this.departments.set(d));
      this.apiService.getLocations().subscribe(l => this.locations.set(l));
      this.apiService.getDeptLocations().subscribe(dl => this.deptLocations.set(dl));
      this.apiService.getEmployees().subscribe(e => this.employees.set(e));
      this.apiService.getShifts().subscribe(s => this.shifts.set(s));
    }
  }

  getFilteredLocations(): Location[] {
    if (!this.selectedDeptCode) return this.locations();
    const linked = this.deptLocations()
      .filter(dl => dl.deptCode === this.selectedDeptCode)
      .map(dl => dl.locCode);
    if (linked.length > 0) {
      return this.locations().filter(l => linked.includes(l.locCode));
    }
    return this.locations();
  }

  getFilteredEmployees(): Employee[] {
    let list = this.employees();
    if (this.selectedDeptCode) {
      list = list.filter(e => e.deptCode === this.selectedDeptCode);
    }
    if (this.selectedLocCode) {
      list = list.filter(e => e.locCode === this.selectedLocCode);
    }
    if (this.selectedJrsrInd) {
      list = list.filter(e => e.jrsrInd === this.selectedJrsrInd);
    }
    return list;
  }

  getSelectedEmployee(): Employee | undefined {
    if (!this.selectedEmpNo) return undefined;
    return this.employees().find(e => e.empNo === this.selectedEmpNo);
  }

  getSelectedEmployeeShift(): Shift | undefined {
    if (!this.selectedEmpNo) return undefined;
    return this.shifts().find(s => s.empNo === this.selectedEmpNo);
  }

  onDeptChange(): void {
    this.selectedLocCode = null;
    this.runEnquiry();
  }

  get reportType(): AttendanceReportType | null {
    return this.filterType === 'DETAIL' || this.filterType === 'SHORTAGE' ? this.filterType : null;
  }

  private filters(): Record<string, string> {
    const values: Record<string, string> = { fromDate: this.fromDate, toDate: this.toDate };
    if (this.selectedEmpNo) values['empNo'] = this.selectedEmpNo;
    if (this.selectedDeptCode != null) values['deptCode'] = String(this.selectedDeptCode);
    if (this.selectedLocCode != null) values['locCode'] = String(this.selectedLocCode);
    if (this.selectedJrsrInd) values['jrsrInd'] = this.selectedJrsrInd;
    return values;
  }

  private datesValid(): boolean {
    if (!this.fromDate || !this.toDate || this.fromDate > this.toDate) {
      this.enquiryError.set('Choose a valid start and end date.');
      return false;
    }
    return true;
  }

  runEnquiry(background = false): void {
    if (background) {
      if (this.enquiry && !this.enquiry.closed) return;
    } else {
      this.enquiry?.unsubscribe();
      this.enquiryError.set('');
      this.exportError.set('');
      this.report.set(null);
      this.transactionResults.set([]);
    }
    if (!this.datesValid()) return;
    if (!background) this.isLoading.set(true);

    const reportType = this.reportType;
    const enquiry: Observable<unknown> = reportType
      ? this.apiService.getAttendanceReport(reportType, this.filters()).pipe(
        tap(report => {
          if (!report.employees.some(group => group.employee.id === this.selectedReportEmployeeId())) {
            this.selectedReportEmployeeId.set(report.employees[0]?.employee.id ?? null);
          }
          this.report.set(report);
        })
      )
      : this.apiService.getTransactionEnquiry(this.filterType, this.selectedEmpNo || undefined,
        this.selectedDeptCode ?? undefined, this.fromDate, this.toDate, this.selectedLocCode ?? undefined,
        this.selectedJrsrInd || undefined).pipe(tap(results => this.transactionResults.set(results)));

    this.enquiry = enquiry.pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => {
        if (!background) this.isLoading.set(false);
      })
    ).subscribe({
      next: () => this.enquiryError.set(''),
      error: (err: { error?: { message?: string } }) => {
        if (!background) this.enquiryError.set(err.error?.message || 'Could not load attendance records.');
      }
    });
  }

  moveEmployeeTab(event: KeyboardEvent, index: number, employees: AttendanceReport['employees']): void {
    const count = employees.length;
    let next: number;
    switch (event.key) {
      case 'ArrowLeft': next = (index - 1 + count) % count; break;
      case 'ArrowRight': next = (index + 1) % count; break;
      case 'Home': next = 0; break;
      case 'End': next = count - 1; break;
      default: return;
    }
    event.preventDefault();
    this.selectedReportEmployeeId.set(employees[next].employee.id);
    const tab = event.currentTarget as HTMLButtonElement;
    tab.parentElement?.querySelectorAll<HTMLButtonElement>('[role="tab"]')[next]?.focus();
  }

  employeeContext(employee: AttendanceReport['employees'][number]['employee']): string {
    return [employee.company, employee.department, employee.jobTitle, employee.grade].filter(Boolean).join(' · ');
  }

  statusBadgeClass(status: string): string {
    switch (status) {
      case 'Absent': return 'badge-danger';
      case 'Scheduled': return 'badge-info';
      case 'Weekly holiday': return 'status-holiday';
      case 'Rest day': return 'badge-secondary';
      case 'Missing punch': return 'status-missing-punch';
      case 'Shortage': return 'badge-warning';
      case 'Complete': return 'badge-success';
      case 'No shift': return 'status-no-shift';
      default:
        if (status.startsWith('Half-day leave')) return 'status-half-day-leave';
        if (status.startsWith('Leave')) return 'status-leave';
        return 'badge-secondary';
    }
  }

  hours(minutes: number): string {
    return Math.floor(minutes / 60) + ':' + String(minutes % 60).padStart(2, '0');
  }

  shortageDuration(minutes: number): string {
    const arabic = this.language.language() === 'ar';
    return this.hours(minutes).replace(':', arabic ? ' س ' : ' h ') + (arabic ? ' د' : ' min');
  }

  exportReport(format: 'pdf' | 'excel'): void {
    const type = this.reportType;
    if (!type || !this.datesValid()) return;
    const reportName = format === 'pdf' ? 'attendance' : `attendance_${type.toLowerCase()}`;
    const filename = `${reportName}_${this.fromDate}_${this.toDate}.${format === 'pdf' ? 'pdf' : 'xlsx'}`;
    this.isExporting.set(true);
    this.exportError.set('');
    this.apiService.downloadAttendanceReport(type, this.filters(), format).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = filename;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
        this.isExporting.set(false);
      },
      error: () => {
        this.isExporting.set(false);
        this.exportError.set('Could not download the attendance report.');
      }
    });
  }
}
