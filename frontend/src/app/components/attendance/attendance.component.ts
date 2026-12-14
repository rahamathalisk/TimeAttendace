import { SuccessToastService } from '../../core/services/success-toast.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, DestroyRef, OnInit, signal, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DialogService } from '../../core/services/dialog.service';
import { AttendanceEntry, Department, Employee } from '../../core/models/models';

export type AttendanceView = 'adjustments' | 'devices';

@Component({
  selector: 'app-attendance',
  standalone: true,
  imports: [TranslatePipe, CommonModule, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
  templateUrl: './attendance.component.html',
  styleUrls: ['./attendance.component.scss']
})
export class AttendanceComponent implements OnInit {
  private readonly language = inject(LanguageService);
  private readonly destroyRef = inject(DestroyRef);
  activeView = signal<AttendanceView>('adjustments');
  employees = signal<Employee[]>([]);
  departments = signal<Department[]>([]);
  entries = signal<AttendanceEntry[]>([]);
  mobRegs = signal<any[]>([]);
  isLoading = signal<boolean>(false);
  isSubmitting = signal<boolean>(false);
  readonly loadingPin = signal(false);
  readonly updatingPunchAccess = signal(false);
  private readonly successToast = inject(SuccessToastService);
  private readonly errorMessage = createErrorToast();

  viewDevicePin(empNo: string): void {
    if (this.loadingPin() || !this.authService.isFullAdmin()) return;
    this.loadingPin.set(true);
    this.errorMessage.clear();
    this.apiService.viewMobileRegistrationPin(empNo).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.loadingPin.set(false))
    ).subscribe({
      next: ({pin}) => {
        if (this.activeView() !== 'devices') return;
        void this.dialogService.alert({title: 'Attendance PIN', message: String(pin), variant: 'primary'});
      },
      error: response => this.errorMessage.show(
        response.status === 404 ? 'No active PIN is configured.' : 'Could not load the attendance PIN.')
    });
  }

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

  constructor(
    private apiService: ApiService,
    private route: ActivatedRoute,
    private router: Router,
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
      const view = params['view'];
      if (view === 'process' || !this.authService.isFullAdmin()) {
        void this.router.navigateByUrl('/reports', { replaceUrl: true });
        return;
      }
      this.activeView.set(view === 'devices' ? 'devices' : 'adjustments');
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

  async submitManualEntry(): Promise<void> {
    if (this.isSubmitting()) return;
    if (!this.selectedEmpNo || !this.entryDate || !this.entryTime) {
      this.errorMessage.show('Please select an employee, entry date, and time.');
      return;
    }

    if (!await this.dialogService.confirmChange('save')) return;
    this.isSubmitting.set(true);
    this.errorMessage.clear();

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
        this.successToast.show('Attendance adjustment recorded successfully!');
        this.entryDate = this.getLocalDateStr();
        this.entryType = 'IN';
        this.entryTime = '08:00';
        this.entryTimeTo = '10:00';
        this.noOfHrs = 2;
        this.reason = '';
        this.workLocation = '';

        this.apiService.getManualEntries().subscribe(d => this.entries.set(d));
      },
      error: (err) => {
        this.isSubmitting.set(false);
        const msg = err?.error?.message || 'Failed to record attendance entry. Please check the entered parameters.';
        this.errorMessage.show(msg);
      }
    });
  }

  async deleteManualEntry(entry: AttendanceEntry): Promise<void> {
    const id = entry.docNo || entry.entryId;
    if (!id) return;
    const confirmed = await this.dialogService.confirm({
      title: 'Delete Adjustment Entry',
      message: this.language.message("Are you sure you want to delete adjustment entry #{0} for Emp #{1}?", id, entry.empNo),
      confirmText: 'Delete',
      cancelText: 'Cancel',
      variant: 'danger'
    });
    if (!confirmed) return;

    this.apiService.deleteManualEntry(id).subscribe({
      next: () => {
        this.successToast.show(this.language.message("Adjustment entry #{0} deleted.", id));

        this.apiService.getManualEntries().subscribe(d => this.entries.set(d));
      },
      error: (err) => {
        this.errorMessage.show(err?.error?.message || 'Failed to delete adjustment entry.');
      }
    });
  }

  async changePunchAccess(empNo: string, stopped: boolean): Promise<void> {
    if (this.updatingPunchAccess() || !this.authService.isFullAdmin()) return;
    this.updatingPunchAccess.set(true);
    const confirmed = await this.dialogService.confirm({
      title: stopped ? 'Stop mobile punches' : 'Resume mobile punches',
      message: this.language.message(stopped
        ? 'Stop mobile IN and OUT punches for employee #{0}?'
        : 'Allow mobile IN and OUT punches again for employee #{0}?', empNo),
      confirmText: stopped ? 'Stop punches' : 'Resume punches',
      variant: stopped ? 'warning' : 'primary'
    });
    if (!confirmed || this.destroyRef.destroyed) {
      this.updatingPunchAccess.set(false);
      return;
    }
    this.errorMessage.clear();
    this.apiService.setMobilePunchesStopped(empNo, stopped, this.deviceResetReason).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.updatingPunchAccess.set(false))
    ).subscribe({
      next: () => {
        this.mobRegs.update(rows => rows.map(row => row.empNo === empNo ? { ...row, punchesStopped: stopped } : row));
        this.deviceResetReason = '';
        this.successToast.show(stopped ? 'Mobile punches stopped.' : 'Mobile punches resumed.');
      },
      error: error => this.errorMessage.show(error.error?.message || 'Could not change mobile punch access.')
    });
  }

  async resetDevice(m: any): Promise<void> {
    const id = m.mobRegId || m.id;
    if (!id) return;
    const confirmed = await this.dialogService.confirm({
      title: 'Reset Mobile Registration',
      message: this.language.message("Are you sure you want to reset mobile registration for Employee #{0}?", m.empNo),
      confirmText: 'Reset Device',
      cancelText: 'Cancel',
      variant: 'warning',
      icon: 'pi-refresh'
    });
    if (confirmed) {
      this.apiService.resetMobileRegistration(id, this.deviceResetReason || 'Admin Reset').subscribe({
        next: () => {
          this.deviceResetReason = '';
          this.successToast.show(this.language.message("Device registration for Employee #{0} reset and logged.", m.empNo));

          this.loadMobileRegistrations();
        },
        error: (err) => {
          this.errorMessage.show(err?.error?.message || 'Failed to reset mobile registration.');
        }
      });
    }
  }

  async deleteDeviceByEmpNo(m: any): Promise<void> {
    const empNo = m.empNo;
    if (!empNo) return;
    const confirmed = await this.dialogService.confirm({
      title: 'Delete Mobile Registration',
      message: this.language.message("Are you sure you want to delete mobile registration for Employee #{0}? The employee will be able to register a new phone.", empNo),
      confirmText: 'Delete Registration',
      cancelText: 'Cancel',
      variant: 'danger'
    });
    if (confirmed) {
      this.apiService.deleteMobileRegistration(empNo, this.deviceResetReason || 'Admin Deletion').subscribe({
        next: () => {
          this.deviceResetReason = '';
          this.successToast.show(this.language.message("Mobile registration for Employee #{0} deleted and logged.", empNo));

          this.loadMobileRegistrations();
        },
        error: (err: any) => {
          this.errorMessage.show(err?.error?.message || 'Failed to delete mobile registration.');
        }
      });
    }
  }
}
