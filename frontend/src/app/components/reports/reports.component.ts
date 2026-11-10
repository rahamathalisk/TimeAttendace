import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import {
  Department,
  Location,
  DeptLocation,
  Employee,
  Shift,
  AttendanceEnquiryItem,
  AttendanceTransactionItem
} from '../../core/models/models';

@Component({
  selector: 'app-reports',
  standalone: true,
  imports: [CommonModule, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
  templateUrl: './reports.component.html',
  styleUrls: ['./reports.component.scss']
})
export class ReportsComponent implements OnInit {
  departments = signal<Department[]>([]);
  locations = signal<Location[]>([]);
  deptLocations = signal<DeptLocation[]>([]);
  employees = signal<Employee[]>([]);
  shifts = signal<Shift[]>([]);
  enquiryResults = signal<AttendanceEnquiryItem[]>([]);
  transactionResults = signal<AttendanceTransactionItem[]>([]);
  isLoading = signal<boolean>(false);
  isExporting = signal<boolean>(false);
  errorMessage = signal<string>('');

  // Filters (Matching legacy time-attendance-enquiry.xhtml & dept-attendace-list.xhtml)
  selectedDeptCode: number | null = null;
  selectedLocCode: number | null = null;
  selectedEmpNo = '';
  selectedJrsrInd = '';
  filterType: 'AR' | 'IO' | 'O' | 'P' = 'AR';
  fromDate = this.getLocalDateStr(new Date(Date.now() - 7 * 24 * 3600 * 1000));
  toDate = this.getLocalDateStr(new Date());

  constructor(
    private apiService: ApiService,
    public authService: AuthService,
    private route: ActivatedRoute
  ) {}

  private getLocalDateStr(d: Date = new Date()): string {
    const year = d.getFullYear();
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  isAdminOrManager(): boolean {
    return this.authService.isAdmin() || this.authService.isManager();
  }

  ngOnInit(): void {
    if (this.authService.isEmployee()) {
      this.selectedEmpNo = this.authService.currentUser()?.empNo || '101';
    }
    this.route.queryParams.subscribe(() => {
      this.runEnquiry();
    });
    this.loadFilters();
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

  runEnquiry(): void {
    this.errorMessage.set('');
    if (this.authService.isEmployee()) {
      this.selectedEmpNo = this.authService.currentUser()?.empNo || '101';
      this.selectedDeptCode = null;
      this.selectedLocCode = null;
    }
    this.isLoading.set(true);

    if (this.filterType === 'AR') {
      this.apiService.getAttendanceEnquiry(
        this.selectedEmpNo || undefined,
        this.selectedDeptCode || undefined,
        this.fromDate,
        this.toDate,
        this.selectedLocCode || undefined,
        this.selectedJrsrInd || undefined
      ).subscribe({
        next: (results: AttendanceEnquiryItem[]) => {
          this.enquiryResults.set(results);
          this.isLoading.set(false);
        },
        error: (err: any) => {
          this.isLoading.set(false);
          this.errorMessage.set(err?.error?.message || 'Failed to load attendance enquiry records.');
        }
      });
    } else {
      this.apiService.getTransactionEnquiry(
        this.filterType,
        this.selectedEmpNo || undefined,
        this.selectedDeptCode || undefined,
        this.fromDate,
        this.toDate,
        this.selectedLocCode || undefined,
        this.selectedJrsrInd || undefined
      ).subscribe({
        next: (results: AttendanceTransactionItem[]) => {
          this.transactionResults.set(results);
          this.isLoading.set(false);
        },
        error: (err: any) => {
          this.isLoading.set(false);
          this.errorMessage.set(err?.error?.message || 'Failed to load attendance transactions.');
        }
      });
    }
  }

  downloadPdf(): void {
    this.isExporting.set(true);
    this.errorMessage.set('');
    const empNo = this.authService.isEmployee() ? (this.authService.currentUser()?.empNo || '101') : (this.selectedEmpNo || undefined);
    const deptCode = this.isAdminOrManager() ? (this.selectedDeptCode || undefined) : undefined;
    const locCode = this.isAdminOrManager() ? (this.selectedLocCode || undefined) : undefined;
    const jrsrInd = this.isAdminOrManager() ? (this.selectedJrsrInd || undefined) : undefined;
    this.apiService.downloadSummaryPdf(
      deptCode,
      this.fromDate,
      this.toDate,
      empNo,
      locCode,
      jrsrInd
    ).subscribe({
      next: (blob) => {
        this.isExporting.set(false);
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        const filename = empNo
          ? `attendance_${empNo}_${this.fromDate}_${this.toDate}.pdf`
          : `attendance_summary_${this.fromDate}_${this.toDate}.pdf`;
        a.download = filename;
        a.click();
      },
      error: () => {
        this.isExporting.set(false);
        this.errorMessage.set('Failed to generate PDF summary.');
      }
    });
  }

  downloadExcel(): void {
    this.isExporting.set(true);
    this.errorMessage.set('');
    const empNo = this.authService.isEmployee() ? (this.authService.currentUser()?.empNo || '101') : (this.selectedEmpNo || undefined);
    const deptCode = this.isAdminOrManager() ? (this.selectedDeptCode || undefined) : undefined;
    const locCode = this.isAdminOrManager() ? (this.selectedLocCode || undefined) : undefined;
    const jrsrInd = this.isAdminOrManager() ? (this.selectedJrsrInd || undefined) : undefined;
    this.apiService.downloadSummaryExcel(
      deptCode,
      this.fromDate,
      this.toDate,
      empNo,
      locCode,
      jrsrInd
    ).subscribe({
      next: (blob) => {
        this.isExporting.set(false);
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        const filename = empNo
          ? `attendance_${empNo}_${this.fromDate}_${this.toDate}.xlsx`
          : `attendance_ledger_${this.fromDate}_${this.toDate}.xlsx`;
        a.download = filename;
        a.click();
      },
      error: () => {
        this.isExporting.set(false);
        this.errorMessage.set('Failed to export Excel spreadsheet.');
      }
    });
  }
}
