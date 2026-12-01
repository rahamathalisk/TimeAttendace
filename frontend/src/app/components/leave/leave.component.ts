import { toLocalIso } from '../../core/date/date-format';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DialogService } from '../../core/services/dialog.service';
import {
  LeaveType,
  LeaveBalance,
  LeaveBalanceRequest,
  LeaveAccrualLog,
  LeaveApply,
  LeaveResumptionRequest,
  Employee
} from '../../core/models/models';

type LeaveTab = 'apply' | 'balance' | 'approve' | 'history';

@Component({
  selector: 'app-leave',
  standalone: true,
  imports: [CommonModule, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
  templateUrl: './leave.component.html',
  styleUrls: ['./leave.component.scss']
})
export class LeaveComponent implements OnInit {
  activeTab = signal<LeaveTab>('apply');
  isLoading = signal<boolean>(false);
  isAccruing = signal(false);
  successMsg = signal<string>('');
  errorMsg = signal<string>('');

  leaveTypes = signal<LeaveType[]>([]);
  leaveTypeCatalogLoaded = signal(false);
  balances = signal<LeaveBalance[]>([]);
  accrualLogs = signal<LeaveAccrualLog[]>([]);
  applications = signal<LeaveApply[]>([]);
  pendingApprovals = signal<LeaveApply[]>([]);
  pendingResumptions = signal<LeaveApply[]>([]);
  employees = signal<Employee[]>([]);

  // Apply Form Model
  selectedEmpNo = '';
  selectedLeaveTypeId: number | null = null;
  fromDate = toLocalIso(new Date());
  toDate = toLocalIso(new Date());
  reason = '';
  contactPhone = '';

  // Enter / Adjust Initial Leave Balance Modal
  showBalanceModal = signal<boolean>(false);
  private pendingOpenInitialModal = false;
  balanceForm: LeaveBalanceRequest = {
    empNo: '',
    leaveTypeId: 1,
    leaveYear: new Date().getFullYear(),
    openingBalance: 0,
    entitledDays: 30,
    accruedDays: 2.5,
    usedDays: 0,
    setupType: 'INITIAL_SETUP',
    remarks: 'Initial employee leave balance setup (Kuwait Labour Law)'
  };

  // Resumption Modal
  showResumptionModal = signal<boolean>(false);
  resumptionApp: LeaveApply | null = null;
  resumptionDate = toLocalIso(new Date());
  resumptionRemarks = 'Duty resumed';

  // Rejection Modal
  showRejectModal = signal<boolean>(false);
  rejectAppId: number | null = null;
  rejectDocNo: number | null = null;
  rejectComments = '';
  rejectModalError = signal<string>('');

  constructor(
    private apiService: ApiService,
    public authService: AuthService,
    private route: ActivatedRoute,
    private router: Router,
    private dialogService: DialogService
  ) {}

  getEffectiveEmpNo(): string {
    if (this.authService.isEmployee()) {
      return this.authService.currentUser()?.empNo || '101';
    }
    return this.selectedEmpNo || this.authService.currentUser()?.empNo || '101';
  }

  ngOnInit(): void {
    const user = this.authService.currentUser();
    if (user) {
      this.selectedEmpNo = user.empNo;
      this.balanceForm.empNo = user.empNo;
    }
    this.loadAllData();

    this.route.queryParams.subscribe(params => {
      const tabParam = params['tab'] || params['view'];
      const actionParam = params['action'];

      if (tabParam === 'resumption' || tabParam === 'history') {
        this.setTab('history');
      } else if (tabParam === 'balance') {
        this.setTab('balance');
      } else if (tabParam === 'approve') {
        this.setTab('approve');
      } else if (tabParam === 'apply') {
        this.setTab('apply');
      }

      if (actionParam && this.authService.isAdmin()) {
        // Clear the one-shot action parameter from the URL so page refresh doesn't re-trigger
        // and clicking the same top-menu option again always fires
        this.router.navigate([], {
          relativeTo: this.route,
          queryParams: { action: null },
          queryParamsHandling: 'merge',
          replaceUrl: true
        });

        if (actionParam === 'initial-setup') {
          if (this.balances().length > 0 && !this.isLoading()) {
            this.openBalanceModal('INITIAL_SETUP');
          } else {
            this.pendingOpenInitialModal = true;
          }
        } else if (actionParam === 'monthly-accrual') {
          this.onRunMonthlyAccrual();
        }
      }
    });
  }

  setTab(tab: LeaveTab): void {
    if (this.authService.isEmployee() && tab === 'approve') {
      return;
    }
    this.activeTab.set(tab);
    this.successMsg.set('');
    this.errorMsg.set('');
    if (tab === 'approve' && this.authService.isAdmin()) {
      this.loadPendingApprovals();
      this.loadPendingResumptions();
    } else if (tab === 'history') {
      this.loadApplications();
    } else if (tab === 'balance') {
      this.loadBalances();
    }
  }

  loadAllData(): void {
    this.isLoading.set(true);
    this.apiService.getLeaveTypes().subscribe({
      next: (types) => {
        this.leaveTypes.set(types);
        if (types.length > 0 && !this.selectedLeaveTypeId) {
          this.selectedLeaveTypeId = types[0].leaveTypeId;
        }
        this.leaveTypeCatalogLoaded.set(true);
      },
      error: () => this.errorMsg.set('Could not load leave types.')
    });

    if (this.authService.isAdmin()) {
      this.apiService.getEmployees().subscribe(emps => {
        this.employees.set(emps);
        if (emps.length > 0 && !this.selectedEmpNo) {
          this.selectedEmpNo = emps[0].empNo;
        }
        this.loadBalances();
        this.loadApplications();
      });
      this.loadPendingApprovals();
      this.loadPendingResumptions();
    } else {
      this.selectedEmpNo = this.getEffectiveEmpNo();
      this.loadBalances();
      this.loadApplications();
    }
  }

  loadBalances(): void {
    const empNo = this.getEffectiveEmpNo();
    this.apiService.getLeaveBalances(empNo, new Date().getFullYear()).subscribe({
      next: (bals) => {
        this.balances.set(bals);
        this.isLoading.set(false);
        if (this.pendingOpenInitialModal) {
          this.pendingOpenInitialModal = false;
          this.openBalanceModal('INITIAL_SETUP');
        }
      },
      error: () => {
        this.isLoading.set(false);
        this.pendingOpenInitialModal = false;
      }
    });
    this.loadAccrualLogs();
  }

  loadAccrualLogs(): void {
    const empNo = this.getEffectiveEmpNo();
    this.apiService.getLeaveAccrualLogs(empNo).subscribe({
      next: (logs) => this.accrualLogs.set(logs || []),
      error: () => this.accrualLogs.set([])
    });
  }

  loadApplications(): void {
    const empNo = this.getEffectiveEmpNo();
    this.apiService.getLeaveApplications(empNo).subscribe(apps => {
      this.applications.set(apps);
    });
  }

  loadPendingApprovals(): void {
    if (!this.authService.isAdmin()) return;
    this.apiService.getPendingApprovals().subscribe(pend => {
      this.pendingApprovals.set(pend);
    });
  }

  loadPendingResumptions(): void {
    if (!this.authService.isAdmin()) return;
    this.apiService.getPendingResumptions().subscribe(resums => {
      this.pendingResumptions.set(resums);
    });
  }

  calculateDays(): number {
    if (!this.fromDate || !this.toDate) return 0;
    const [sy, sm, sd] = this.fromDate.split('-').map(Number);
    const [ey, em, ed] = this.toDate.split('-').map(Number);
    const start = Date.UTC(sy, sm - 1, sd);
    const end = Date.UTC(ey, em - 1, ed);
    const diff = end - start;
    if (diff < 0) return 0;
    return Math.round(diff / (1000 * 3600 * 24)) + 1;
  }

  getLeaveName(bal: any): string {
    return bal?.leaveType?.leaveName || bal?.leaveName || 'Leave';
  }

  getLeaveCode(bal: any): string {
    return bal?.leaveType?.leaveCode || bal?.leaveCode || 'LV';
  }

  getAppLeaveName(app: any): string {
    if (app?.leaveName) return app.leaveName;
    if (app?.leaveType?.leaveName) return app.leaveType.leaveName;
    const found = this.leaveTypes().find(t => t.leaveTypeId === app?.leaveTypeId);
    return found ? found.leaveName : 'Annual Leave';
  }

  getAppEmpName(app: any): string {
    if (app?.empName) return app.empName;
    const found = this.employees().find(e => e.empNo === app?.empNo);
    return found ? found.empName : `Employee #${app?.empNo || ''}`;
  }

  getAppDeptName(app: any): string {
    if (app?.deptName) return app.deptName;
    return '-';
  }

  selectedLeaveBalance(): LeaveBalance | undefined {
    return this.balances().find(b =>
      b.leaveTypeId === this.selectedLeaveTypeId ||
      (b as any).leaveType?.leaveTypeId === this.selectedLeaveTypeId
    );
  }

  // --- 1. SIMPLIFIED APPLY ---
  onSubmitApplication(): void {
    if (!this.selectedLeaveTypeId || !this.fromDate || !this.toDate || !this.reason.trim()) {
      this.errorMsg.set('Please fill in all required fields.');
      return;
    }

    const days = this.calculateDays();
    if (days <= 0) {
      this.errorMsg.set('To Date must be on or after From Date.');
      return;
    }

    const effectiveEmpNo = this.getEffectiveEmpNo();
    const emp = this.employees().find(e => e.empNo === effectiveEmpNo);

    const payload: Partial<LeaveApply> = {
      empNo: effectiveEmpNo,
      empSeq: emp ? emp.empSeq : 1,
      leaveTypeId: this.selectedLeaveTypeId,
      fromDate: this.fromDate,
      toDate: this.toDate,
      totalDays: days,
      isHalfDay: 'N',
      halfDayType: undefined,
      reason: this.reason.trim(),
      contactPhone: this.contactPhone ? this.contactPhone.trim() : undefined
    };

    this.apiService.applyLeave(payload).subscribe({
      next: (created) => {
        const docLabel = created?.docNo || created?.leaveAppId || '';
        this.successMsg.set(`Leave request ${docLabel ? '#' + docLabel + ' ' : ''}submitted successfully! Awaiting supervisor approval.`);
        this.errorMsg.set('');
        this.reason = '';
        this.loadBalances();
        this.loadApplications();
        this.loadPendingApprovals();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.set(err.error?.message || 'Error submitting leave request.');
      }
    });
  }

  // --- 2. 1-CLICK APPROVE & BALANCE DEDUCTION ---
  onApprove(appId: number, docNo?: number): void {
    const label = docNo || appId;
    this.apiService.approveLeave(appId, 'Approved by manager').subscribe({
      next: () => {
        this.successMsg.set(`Leave #${label} approved! Days deducted from employee balance.`);
        this.errorMsg.set('');
        this.loadPendingApprovals();
        this.loadBalances();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.set(err.error?.message || 'Failed to approve leave application.');
      }
    });
  }

  openRejectModal(appId: number, docNo?: number): void {
    this.rejectAppId = appId;
    this.rejectDocNo = docNo || appId;
    this.rejectComments = '';
    this.rejectModalError.set('');
    this.showRejectModal.set(true);
  }

  closeRejectModal(): void {
    this.showRejectModal.set(false);
    this.rejectAppId = null;
    this.rejectDocNo = null;
    this.rejectModalError.set('');
  }

  confirmReject(): void {
    if (!this.rejectAppId) return;
    if (!this.rejectComments || !this.rejectComments.trim()) {
      this.rejectModalError.set('Please enter a reason for rejection.');
      return;
    }

    const targetAppId = this.rejectAppId;
    const targetLabel = this.rejectDocNo || this.rejectAppId;
    const reasonText = this.rejectComments.trim();

    this.apiService.rejectLeave(targetAppId, reasonText).subscribe({
      next: () => {
        this.closeRejectModal();
        this.successMsg.set(`Leave #${targetLabel} rejected.`);
        this.errorMsg.set('');
        this.loadPendingApprovals();
        this.loadBalances();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.rejectModalError.set(err.error?.message || 'Failed to reject leave request.');
      }
    });
  }

  // --- 3. INITIAL EMPLOYEE LEAVE SETUP / ADJUST LEAVE BALANCE & KUWAIT LABOUR LAW ---
  openBalanceModal(mode: 'INITIAL_SETUP' | 'MANUAL_ADJUST' = 'INITIAL_SETUP'): void {
    const currentEmp = this.selectedEmpNo || (this.employees()[0]?.empNo || '101');
    const existingAnnual = this.balances().find(b => this.getLeaveCode(b) === 'ANNUAL');
    this.balanceForm = {
      empNo: currentEmp,
      leaveTypeId: existingAnnual?.leaveTypeId || (this.leaveTypes()[0]?.leaveTypeId || 1),
      leaveYear: new Date().getFullYear(),
      openingBalance: existingAnnual ? existingAnnual.openingBalance : 0,
      entitledDays: existingAnnual ? existingAnnual.entitledDays : 30,
      accruedDays: existingAnnual ? existingAnnual.accruedDays : 2.5,
      usedDays: existingAnnual ? existingAnnual.usedDays : 0,
      setupType: mode,
      remarks: mode === 'INITIAL_SETUP'
        ? 'Initial employee leave balance setup in system'
        : 'Manual leave balance adjustment'
    };
    this.showBalanceModal.set(true);
  }

  closeBalanceModal(): void {
    this.showBalanceModal.set(false);
  }

  getModalRawLeave(): number {
    const open = Number(this.balanceForm.openingBalance || 0);
    const ent = Number(this.balanceForm.entitledDays || 0);
    const acc = Number(this.balanceForm.accruedDays || 0);
    const used = Number(this.balanceForm.usedDays || 0);
    return Math.round((open + ent + acc - used) * 100) / 100;
  }

  getModalUsableLeave(): number {
    const raw = this.getModalRawLeave();
    const selectedType = this.leaveTypes().find(t => t.leaveTypeId === Number(this.balanceForm.leaveTypeId));
    if (!selectedType || selectedType.leaveCode === 'ANNUAL') {
      return Math.min(90, Math.max(0, raw));
    }
    return Math.max(0, raw);
  }

  getModalIgnoredAbove90(): number {
    const raw = this.getModalRawLeave();
    const selectedType = this.leaveTypes().find(t => t.leaveTypeId === Number(this.balanceForm.leaveTypeId));
    if (!selectedType || selectedType.leaveCode === 'ANNUAL') {
      return raw > 90 ? Math.round((raw - 90) * 100) / 100 : 0;
    }
    return 0;
  }

  saveBalance(): void {
    if (!this.balanceForm.empNo || !this.balanceForm.leaveTypeId) return;

    const targetEmp = this.balanceForm.empNo;
    const ignored = this.getModalIgnoredAbove90();
    this.apiService.saveLeaveBalance(this.balanceForm).subscribe({
      next: () => {
        this.closeBalanceModal();
        const capNote = ignored > 0
          ? ` (Capped at 90 days per Kuwait Labour Law; ${ignored} excess days ignored & tracked)`
          : '';
        this.successMsg.set(`Initial / Updated leave balance saved for Employee #${targetEmp}!${capNote}`);
        this.errorMsg.set('');
        this.loadBalances();
        setTimeout(() => this.successMsg.set(''), 6000);
      },
      error: (err) => {
        this.errorMsg.set(err.error?.message || 'Failed to save leave balance.');
      }
    });
  }

  async onRunMonthlyAccrual(): Promise<void> {
    if (this.isAccruing()) return;
    const confirmed = await this.dialogService.confirm({
      title: 'Run Monthly Leave Accrual',
      message: 'Apply this month’s leave accrual to eligible employees?',
      confirmText: 'Run Accrual',
      variant: 'warning'
    });
    if (!confirmed || this.isAccruing()) return;
    this.isAccruing.set(true);
    this.successMsg.set('');
    this.errorMsg.set('');
    this.apiService.runMonthlyLeaveAccrual().subscribe({
      next: (res) => {
        this.isAccruing.set(false);
        this.successMsg.set(res?.message || 'Monthly accrual (+2.5 days) executed per Kuwait Labour Law!');
        this.errorMsg.set('');
        this.loadBalances();
        setTimeout(() => this.successMsg.set(''), 6000);
      },
      error: (err) => {
        this.isAccruing.set(false);
        this.errorMsg.set(err.error?.message || 'Failed to run monthly accrual.');
      }
    });
  }

  // --- 4. LEAVE RESUMPTION & RESUMPTION APPROVAL ---
  openResumptionModal(app: LeaveApply): void {
    this.resumptionApp = app;
    const todayIso = toLocalIso(new Date());
    // Default resumption date to app.toDate if today is before app.fromDate
    if (app.fromDate && todayIso < app.fromDate) {
      this.resumptionDate = app.toDate || app.fromDate;
    } else {
      this.resumptionDate = todayIso;
    }
    this.resumptionRemarks = 'Duty resumed on schedule';
    this.showResumptionModal.set(true);
  }

  closeResumptionModal(): void {
    this.showResumptionModal.set(false);
    this.resumptionApp = null;
  }

  submitResumption(): void {
    if (!this.resumptionApp?.leaveAppId) return;

    if (this.resumptionApp.fromDate && this.resumptionDate < this.resumptionApp.fromDate) {
      this.errorMsg.set(`Resumption date cannot be earlier than leave From Date (${this.resumptionApp.fromDate}).`);
      return;
    }

    const appId = this.resumptionApp.leaveAppId;
    const docLabel = this.resumptionApp.docNo || this.resumptionApp.leaveAppId;

    const req: LeaveResumptionRequest = {
      resumptionDate: this.resumptionDate,
      remarks: this.resumptionRemarks
    };

    this.apiService.submitLeaveResumption(appId, req).subscribe({
      next: () => {
        this.closeResumptionModal();
        this.successMsg.set(`Resumption request submitted for Leave #${docLabel}! Awaiting approval.`);
        this.errorMsg.set('');
        this.loadApplications();
        this.loadPendingResumptions();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.set(err.error?.message || 'Failed to submit resumption.');
      }
    });
  }

  onApproveResumption(appId: number, docNo?: number): void {
    const label = docNo || appId;
    this.apiService.approveResumption(appId, 'Resumption approved by supervisor').subscribe({
      next: () => {
        this.successMsg.set(`Duty resumption approved for Leave #${label}! Status changed to RESUMED.`);
        this.errorMsg.set('');
        this.loadPendingResumptions();
        this.loadBalances();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.set(err.error?.message || 'Failed to approve resumption.');
      }
    });
  }

  onRejectResumption(appId: number, docNo?: number): void {
    const label = docNo || appId;
    this.apiService.rejectResumption(appId, 'Resumption rejected by supervisor').subscribe({
      next: () => {
        this.successMsg.set(`Resumption rejected for Leave #${label}.`);
        this.errorMsg.set('');
        this.loadPendingResumptions();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.set(err.error?.message || 'Failed to reject resumption.');
      }
    });
  }

  // --- 5. PRINT SLIP ---
  printLeaveSlip(appId: number): void {
    this.apiService.getLeavePrintPdf(appId).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.target = '_blank';
        a.click();
        setTimeout(() => window.URL.revokeObjectURL(url), 60000);
      },
      error: () => {
        this.errorMsg.set('Could not generate PDF leave slip.');
      }
    });
  }
}
