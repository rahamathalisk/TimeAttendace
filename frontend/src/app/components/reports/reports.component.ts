import { ActivatedRoute } from '@angular/router';
import { createErrorToast } from '../../core/services/error-toast.service';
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
  imports: [TranslatePipe, CommonModule, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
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
  readonly selectedReportEmployee = computed(() =>
    this.report()?.employees.find(group => group.employee.id === this.selectedReportEmployeeId()));
  private readonly route = inject(ActivatedRoute, { optional: true });
  readonly exportAll = signal(false);
  readonly exportGroups = computed(() => {
    const selected = this.selectedReportEmployee();
    return this.exportAll() && this.isAdminOrManager() ? this.report()?.employees ?? [] : selected ? [selected] : [];
  });
  transactionResults = signal<AttendanceTransactionItem[]>([]);
  isLoading = signal<boolean>(false);
  isExporting = signal<boolean>(false);
  private readonly errorMessage = createErrorToast();

  // Filters (Matching legacy time-attendance-enquiry.xhtml & dept-attendace-list.xhtml)
  selectedDeptCode: number | null = null;
  selectedLocCode: number | null = null;
  selectedEmpNo = '';
  selectedJrsrInd = '';
  readonly staffLevels = [
    { value: '', label: 'All' },
    { value: 'S', label: 'Senior' },
    { value: 'J', label: 'Junior' }
  ] as const;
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
    const query = this.route?.snapshot.queryParamMap;
    const day = query?.get('day');
    if (this.isAdminOrManager() && query?.get('empNo') && day && /^\d{4}-\d{2}-\d{2}$/.test(day)) {
      this.selectedEmpNo = query.get('empNo')!;
      this.fromDate = this.toDate = day;
    }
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
    this.onLocationChange();
  }

  onLocationChange(): void {
    if (this.selectedEmpNo && !this.getFilteredEmployees().some(e => e.empNo === this.selectedEmpNo)) {
      this.selectedEmpNo = '';
    }
    this.runEnquiry();
  }

  onStaffLevelChange(level: string): void {
    this.selectedJrsrInd = level;
    this.onLocationChange();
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
      this.errorMessage.show('Choose a valid start and end date.');
      return false;
    }
    return true;
  }

  runEnquiry(background = false): void {
    if (background) {
      if (this.enquiry && !this.enquiry.closed) return;
    } else {
      this.enquiry?.unsubscribe();
      this.errorMessage.clear();
      this.report.set(null);
      this.exportAll.set(false);
      this.transactionResults.set([]);
      this.isLoading.set(false);
    }
    if (!this.datesValid()) return;
    if (!background) this.isLoading.set(true);

    const reportType = this.reportType;
    const enquiry: Observable<unknown> = reportType
      ? this.apiService.getAttendanceReport(reportType, background ? { ...this.filters(), background: 'true' } : this.filters()).pipe(
        tap(report => {
          const previous = this.report();
          if (background && previous && (previous.employees.length !== report.employees.length ||
              report.employees.some((group, i) => group.employee.id !== previous.employees[i]?.employee.id))) {
            this.exportAll.set(false);
          }
          if (!report.employees.some(group => group.employee.id === this.selectedReportEmployeeId())) {
            this.selectedReportEmployeeId.set(report.employees[0]?.employee.id ?? null);
          }
          this.report.set(report);
        })
      )
      : this.apiService.getTransactionEnquiry(this.filterType, this.selectedEmpNo || undefined,
        this.selectedDeptCode ?? undefined, this.fromDate, this.toDate, this.selectedLocCode ?? undefined,
        this.selectedJrsrInd || undefined, background).pipe(tap(results => this.transactionResults.set(results)));

    this.enquiry = enquiry.pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => {
        if (!background) this.isLoading.set(false);
      })
    ).subscribe({
      error: (err: { error?: { message?: string } }) => {
        if (!background) this.errorMessage.show(err.error?.message || 'Could not load attendance records.');
      }
    });
  }

  employeeContext(employee: AttendanceReport['employees'][number]['employee']): string {
    return [employee.company, employee.department, employee.jobTitle, employee.grade].filter(Boolean).join(' · ');
  }

  moveEmployeeTab(event: KeyboardEvent, index: number, employees: AttendanceReport['employees']): void {
    const count = employees.length;
    let next: number;
    switch (event.key) {
      case 'ArrowUp': next = (index - 1 + count) % count; break;
      case 'ArrowDown': next = (index + 1) % count; break;
      case 'Home': next = 0; break;
      case 'End': next = count - 1; break;
      default: return;
    }
    event.preventDefault();
    this.selectedReportEmployeeId.set(employees[next].employee.id);
    const tab = event.currentTarget as HTMLButtonElement;
    tab.parentElement?.querySelectorAll<HTMLButtonElement>('[role="tab"]')[next]?.focus();
  }

  statusBadgeClass(status: string): string {
    switch (status) {
      case 'Absent': return 'badge-danger';
      case 'Scheduled': return 'badge-info';
      case 'Weekly holiday': return 'status-holiday';
      case 'Rest day': return 'badge-secondary';
      case 'Missing punch': return 'status-missing-punch';
      case 'Attendance outage': return 'badge-info';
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
    const report = this.report();
    const groups = this.exportGroups();
    if (this.isExporting() || !type || !groups.length || !report || !this.datesValid()) return;
    const filters: Record<string, string> = { ...this.filters(), fromDate: report.from, toDate: report.to };
    if (groups.length === 1) filters['empNo'] = groups[0].employee.number;
    const reportName = format === 'pdf' ? 'attendance' : `attendance_${type.toLowerCase()}`;
    const filename = `${reportName}_${groups.length === 1 ? groups[0].employee.number : 'all'}_${report.from}_${report.to}.${format === 'pdf' ? 'pdf' : 'xlsx'}`;
    this.isExporting.set(true);
    this.errorMessage.clear();
    this.apiService.downloadAttendanceReport(type, filters, format, groups.map(g => g.employee.id)).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = filename;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
        this.isExporting.set(false);
      },
      error: response => {
        this.isExporting.set(false);
        this.errorMessage.show(response.status === 409 ? 'The employee list changed. Refresh the report before downloading.'
          : 'Could not download the attendance report.');
      }
    });
  }
}
