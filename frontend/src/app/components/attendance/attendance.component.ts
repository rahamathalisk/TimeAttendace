import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, OnInit, signal, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DialogService } from '../../core/services/dialog.service';
import { AttendanceEntry, Department, Employee } from '../../core/models/models';

export type AttendanceView = 'adjustments' | 'devices' | 'process';

@Component({
  selector: 'app-attendance',
  standalone: true,
  imports: [CommonModule, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
  templateUrl: './attendance.component.html',
  styleUrls: ['./attendance.component.scss']
})
export class AttendanceComponent implements OnInit {
  activeView = signal<AttendanceView>('adjustments');
  employees = signal<Employee[]>([]);
  departments = signal<Department[]>([]);
  entries = signal<AttendanceEntry[]>([]);
  mobRegs = signal<any[]>([]);
  isLoading = signal<boolean>(false);
  isSubmitting = signal<boolean>(false);
  successMessage = signal<string>('');
  errorMessage = signal<string>('');
  calcMessage = signal<string>('');
  calcError = signal<string>('');

  // Form Model (matching legacy emp-in-out.xhtml)
  selectedEmpNo = '';
  entryDate = this.getLocalDateStr();
  entryTime = '08:00';
  entryTimeTo = '10:00';
  noOfHrs = 2.0;
  workLocation = '';
  entryType: 'IN' | 'OUT' | 'PERMISSION' | 'OUT_DUTY' = 'IN';
  reason = '';

  // Registered Devices Filter & Reason (matching legacy user-deletion.xhtml)
  deviceSearchEmpNo = '';
  deviceResetReason = '';

  // Process Daily date
  processDate = this.getLocalDateStr();
  isProcessing = signal<boolean>(false);

  constructor(
    private apiService: ApiService,
    private route: ActivatedRoute,
    private dialogService: DialogService,
    private authService: AuthService
  ) {}

  private getLocalDateStr(d: Date = new Date()): string {
    const year = d.getFullYear();
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  ngOnInit(): void {
    this.route.queryParams.subscribe(params => {
      const v = params['view'] as AttendanceView | undefined;
      const admin = this.authService.isFullAdmin();
      this.activeView.set(v === 'process' || !admin ? 'process' : v === 'devices' ? 'devices' : 'adjustments');
    });
    if (this.authService.isFullAdmin()) {
      this.loadData();
    }
  }

  loadData(): void {
    this.isLoading.set(true);
    this.apiService.getDepartments().subscribe({
      next: (d) => this.departments.set(d),
      error: () => {}
    });

    this.apiService.getEmployees().subscribe({
      next: (d) => {
        this.employees.set(d);
        if (d.length > 0 && !this.selectedEmpNo) {
          this.selectedEmpNo = d[0].empNo;
        }
      }
    });

    this.apiService.getManualEntries().subscribe({
      next: (d) => this.entries.set(d),
      error: () => {}
    });

    this.loadMobileRegistrations();
  }

  loadMobileRegistrations(): void {
    const empFilter = this.deviceSearchEmpNo.trim() || undefined;
    this.apiService.getMobileRegistrations(empFilter).subscribe({
      next: (d) => {
        this.mobRegs.set(d);
        this.isLoading.set(false);
      },
      error: () => {
        this.isLoading.set(false);
      }
    });
  }

  getSelectedEmployee(): Employee | undefined {
    return this.employees().find(e => e.empNo === this.selectedEmpNo);
  }

  getDeptName(deptCode?: number): string {
    if (!deptCode) return '-';
    const d = this.departments().find(x => x.deptCode === deptCode);
    return d ? d.deptName : `Dept #${deptCode}`;
  }

  onTimeRangeChange(): void {
    if (this.entryTime && this.entryTimeTo) {
      const [h1, m1] = this.entryTime.split(':').map(Number);
      const [h2, m2] = this.entryTimeTo.split(':').map(Number);
      if (!isNaN(h1) && !isNaN(m1) && !isNaN(h2) && !isNaN(m2)) {
        const mins = (h2 * 60 + m2) - (h1 * 60 + m1);
        if (mins > 0) {
          this.noOfHrs = Math.round((mins / 60) * 100) / 100;
        }
      }
    }
  }

  submitManualEntry(): void {
    if (!this.selectedEmpNo || !this.entryDate || !this.entryTime) {
      this.errorMessage.set('Please select an employee, entry date, and time.');
      return;
    }

    this.isSubmitting.set(true);
    this.errorMessage.set('');

    const emp = this.employees().find(e => e.empNo === this.selectedEmpNo);
    const isRangeType = this.entryType === 'PERMISSION' || this.entryType === 'OUT_DUTY';

    const payload: Partial<AttendanceEntry> = {
      empNo: this.selectedEmpNo,
      empSeq: emp ? emp.empSeq : 1,
      entryDate: this.entryDate,
      entryTime: this.entryTime,
      entryTimeTo: isRangeType ? this.entryTimeTo : undefined,
      noOfHrs: isRangeType ? this.noOfHrs : undefined,
      workLocation: isRangeType ? this.workLocation : undefined,
      entryType: this.entryType,
      reason: this.reason,
      status: 'A'
    };

    this.apiService.saveManualEntry(payload).subscribe({
      next: () => {
        this.isSubmitting.set(false);
        this.successMessage.set('Attendance adjustment recorded successfully!');
        this.reason = '';
        this.workLocation = '';
        setTimeout(() => this.successMessage.set(''), 4000);
        this.apiService.getManualEntries().subscribe(d => this.entries.set(d));
      },
      error: (err) => {
        this.isSubmitting.set(false);
        const msg = err?.error?.message || 'Failed to record attendance entry. Please check the entered parameters.';
        this.errorMessage.set(msg);
        setTimeout(() => this.errorMessage.set(''), 5000);
      }
    });
  }

  async deleteManualEntry(entry: AttendanceEntry): Promise<void> {
    const id = entry.docNo || entry.entryId;
    if (!id) return;
    const confirmed = await this.dialogService.confirm({
      title: 'Delete Adjustment Entry',
      message: `Are you sure you want to delete adjustment entry #${id} for Emp #${entry.empNo}?`,
      confirmText: 'Delete',
      cancelText: 'Cancel',
      variant: 'danger'
    });
    if (!confirmed) return;

    this.apiService.deleteManualEntry(id).subscribe({
      next: () => {
        this.successMessage.set(`Adjustment entry #${id} deleted.`);
        setTimeout(() => this.successMessage.set(''), 4000);
        this.apiService.getManualEntries().subscribe(d => this.entries.set(d));
      },
      error: (err) => {
        this.errorMessage.set(err?.error?.message || 'Failed to delete adjustment entry.');
      }
    });
  }

  runDailyProcess(): void {
    this.calcMessage.set('');
    this.calcError.set('');
    if (!this.processDate) {
      this.calcError.set('Select the attendance calculation date.');
      return;
    }
    this.isProcessing.set(true);
    this.apiService.processDailyAttendance(this.processDate).subscribe({
      next: (res) => {
        this.isProcessing.set(false);
        this.calcMessage.set(res.message || 'Daily attendance calculation completed successfully!');
        setTimeout(() => this.calcMessage.set(''), 5000);
      },
      error: (err) => {
        this.isProcessing.set(false);
        this.calcError.set(err.error?.message || 'Daily attendance calculation failed.');
      }
    });
  }

  async resetDevice(m: any): Promise<void> {
    const id = m.mobRegId || m.id;
    if (!id) return;
    const confirmed = await this.dialogService.confirm({
      title: 'Reset Mobile Registration',
      message: `Are you sure you want to reset mobile registration for Employee #${m.empNo}?`,
      confirmText: 'Reset Device',
      cancelText: 'Cancel',
      variant: 'warning',
      icon: 'pi-refresh'
    });
    if (confirmed) {
      this.apiService.resetMobileRegistration(id, this.deviceResetReason || 'Admin Reset').subscribe({
        next: () => {
          this.successMessage.set(`Device registration for Employee #${m.empNo} reset and logged.`);
          setTimeout(() => this.successMessage.set(''), 4000);
          this.loadMobileRegistrations();
        },
        error: (err) => {
          this.errorMessage.set(err?.error?.message || 'Failed to reset mobile registration.');
        }
      });
    }
  }

  async deleteDeviceByEmpNo(m: any): Promise<void> {
    const empNo = m.empNo;
    if (!empNo) return;
    const confirmed = await this.dialogService.confirm({
      title: 'Delete Mobile Registration',
      message: `Are you sure you want to delete mobile registration for Employee #${empNo}? The employee will be able to register a new phone.`,
      confirmText: 'Delete Registration',
      cancelText: 'Cancel',
      variant: 'danger'
    });
    if (confirmed) {
      this.apiService.deleteMobileRegistration(empNo, this.deviceResetReason || 'Admin Deletion').subscribe({
        next: () => {
          this.successMessage.set(`Mobile registration for Employee #${empNo} deleted and logged.`);
          setTimeout(() => this.successMessage.set(''), 4000);
          this.loadMobileRegistrations();
        },
        error: (err: any) => {
          this.errorMessage.set(err?.error?.message || 'Failed to delete mobile registration.');
        }
      });
    }
  }
}
