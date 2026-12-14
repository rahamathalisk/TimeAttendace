import { createErrorToast } from '../../core/services/error-toast.service';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { toLocalIso } from '../../core/date/date-format';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, OnInit, computed, signal, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DialogService } from '../../core/services/dialog.service';
import {
  LeaveType,
  ApplicationLeaveType,
  LeaveEmployeeDetails,
  LeaveRequestDetails,
  LeaveBalance,
  LeaveBalanceRequest,
  LeaveAccrualLog,
  LeaveAccrualSchedule,
  LeaveApply,
  LeaveResumptionRequest,
  Employee
} from '../../core/models/models';

type LeaveTab = 'apply' | 'balance' | 'approve' | 'history';

@Component({
  selector: 'app-leave',
  standalone: true,
  imports: [TranslatePipe, CommonModule, FormsModule, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
  templateUrl: './leave.component.html',
  styleUrls: ['./leave.component.scss']
})
export class LeaveComponent implements OnInit {
  readonly language = inject(LanguageService);
  readonly today = new Date();
  readonly currentAccrualMonth = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kuwait', year: 'numeric', month: '2-digit', day: '2-digit'
  }).format(this.today).slice(0, 7);
  accrualMonth = this.currentAccrualMonth;
  activeTab = signal<LeaveTab>('apply');
  isLoading = signal<boolean>(false);
  isAccruing = signal(false);
  savingAccrualRate = signal(false);
  accrualRateDraft: number | null = null;
  accrualSchedule = signal<LeaveAccrualSchedule | null>(null);
  successMsg = signal<string>('');
  private readonly errorMsg = createErrorToast();

  leaveTypes = signal<LeaveType[]>([]);
  applicationLeaveTypes = signal<ApplicationLeaveType[]>([]);
  annualLeaveType = computed(() => this.leaveTypes()
    .filter(type => type.leaveCode.toUpperCase() === 'ANNUAL')
    .sort((first, second) => first.leaveTypeId - second.leaveTypeId)[0]);
  private readonly leaveTypeCatalogLoaded = signal(false);
  private balanceRequest = 0;
  private applicationsRequest = 0;
  holidayDates = signal<ReadonlySet<string> | null>(null);
  balances = signal<LeaveBalance[]>([]);
  accrualLogs = signal<LeaveAccrualLog[]>([]);
  applications = signal<LeaveApply[]>([]);
  pendingApprovals = signal<LeaveApply[]>([]);
  pendingResumptions = signal<LeaveApply[]>([]);
  employees = signal<Employee[]>([]);
  // Apply Form Model
  selectedEmpNo = '';
  selectedLeaveTypeId: number | null = null;
  selectedLeaveYear = new Date().getFullYear();
  fromDate = toLocalIso(new Date());
  toDate = toLocalIso(new Date());
  reason = '';
  contactPhone = '';
  employeeDetails = signal<LeaveEmployeeDetails | null>(null);
  requestDetails = signal<{ id: number; details: LeaveRequestDetails } | null>(null);
  submittedDocumentNo: number | null = null;
  halfDayPeriod: '' | 'AM' | 'PM' = '';
  isExtension = false;
  extensionOf: number | null = null;
  travellingAbroad = false;
  contactAddress = '';
  contactEmail = '';
  contactMobile = '';
  delegateEmpNo = '';
  comments = '';
  attachment: File | null = null;
  submitting = signal(false);

  // Enter / Adjust Initial Leave Balance Modal
  showBalanceModal = signal<boolean>(false);
  private pendingOpenInitialModal = false;
  balanceForm: LeaveBalanceRequest = {
    empNo: '',
    leaveTypeId: 1,
    leaveYear: new Date().getFullYear(),
    openingBalance: 0,
    entitledDays: 30,
    accruedDays: 0,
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
  private readonly rejectModalError = createErrorToast();

  constructor(
    private apiService: ApiService,
    public authService: AuthService,
    private route: ActivatedRoute,
    private router: Router,
    private dialogService: DialogService
  ) {}

  getEffectiveEmpNo(): string {
    if (this.authService.isEmployee()) {
      return this.authService.currentUser()?.empNo || '';
    }
    return this.selectedEmpNo || this.authService.currentUser()?.empNo || '';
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
      } else if (this.activeTab() === 'apply') {
        this.loadApplicationLeaveTypes();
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
          this.setTab('balance');
          setTimeout(() => document.getElementById('leave-accrual-month')?.focus());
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
    this.errorMsg.clear();
    this.showMissingLeaveTypes();
    if (tab === 'approve' && this.authService.isAdmin()) {
      this.loadPendingApprovals();
      this.loadPendingResumptions();
    } else if (tab === 'history') {
      this.loadApplications();
    } else if (tab === 'balance') {
      this.loadBalances();
      this.loadApplications();
      if (this.authService.isFullAdmin()) {
        this.apiService.getLeaveAccrualSchedule().subscribe({
          next: schedule => this.accrualSchedule.set(schedule),
          error: () => this.errorMsg.show('Could not load the accrual schedule.')
        });
      }
    } else if (tab === 'apply') {
      this.loadApplicationLeaveTypes();
      this.loadEmployeeDetails();
      this.loadHolidayDates();
      this.loadBalances();
    }
  }

  loadAllData(): void {
    this.isLoading.set(true);
    this.loadHolidayDates();
    this.apiService.getLeaveTypes().subscribe({
      next: (types) => {
        this.leaveTypes.set(types);
        this.accrualRateDraft = this.annualLeaveType()?.monthlyAccrualDays ?? null;
        this.leaveTypeCatalogLoaded.set(true);
        this.showMissingLeaveTypes();
      },
      error: () => this.errorMsg.show('Could not load leave types.')
    });

    if (this.authService.isAdmin()) {
      this.apiService.getEmployees().subscribe(emps => {
        this.employees.set(emps);
        if (emps.length > 0 && !emps.some(emp => emp.empNo === this.selectedEmpNo)) {
          this.selectedEmpNo = emps[0].empNo;
        }
        if (this.activeTab() === 'apply') this.loadEmployeeDetails();
        this.loadBalances();
        this.loadApplications();
      });
      this.loadPendingApprovals();
      this.loadPendingResumptions();
    } else {
      this.selectedEmpNo = this.getEffectiveEmpNo();
      if (this.activeTab() === 'apply') this.loadEmployeeDetails();
      this.loadBalances();
      this.loadApplications();
    }
  }

  private showMissingLeaveTypes(): void {
    if (this.leaveTypeCatalogLoaded() && !this.leaveTypes().length && this.activeTab() === 'balance') {
      this.errorMsg.show('No active leave types are configured for this database.');
    }
  }

  private loadApplicationLeaveTypes(): void {
    this.apiService.getApplicationLeaveTypes().subscribe({
      next: types => {
        this.applicationLeaveTypes.set(types);
        if (!types.some(type => type.leaveTypeId === this.selectedLeaveTypeId)) {
          this.selectedLeaveTypeId = types[0]?.leaveTypeId ?? null;
          this.resetLeaveSelection();
        }
        if (!types.length && this.activeTab() === 'apply') {
          this.errorMsg.show('No active leave types are configured for this database.');
        }
      },
      error: () => {
        this.applicationLeaveTypes.set([]);
        this.selectedLeaveTypeId = null;
        this.errorMsg.show('Could not load leave types.');
      }
    });
  }

  selectedType(): ApplicationLeaveType | undefined {
    return this.applicationLeaveTypes().find(type => type.leaveTypeId === this.selectedLeaveTypeId);
  }

  resetLeaveSelection(): void {
    this.halfDayPeriod = '';
    this.isExtension = false;
    this.extensionOf = null;
  }

  changeFromDate(date: string): void {
    if (this.fromDate.slice(0, 4) !== date.slice(0, 4)) this.balances.set([]);
    this.fromDate = date;
    this.extensionOf = null;
    this.loadBalances();
  }

  changeApplyEmployee(empNo: string): void {
    this.selectedEmpNo = empNo;
    this.submittedDocumentNo = null;
    this.delegateEmpNo = '';
    this.contactPhone = '';
    this.contactAddress = '';
    this.travellingAbroad = false;
    this.resetLeaveSelection();
    this.balances.set([]);
    this.applications.set([]);
    this.loadEmployeeDetails();
    this.loadBalances();
    this.loadApplications();
  }

  private loadEmployeeDetails(): void {
    const empNo = this.getEffectiveEmpNo();
    if (!empNo || this.employeeDetails()?.empNo === empNo) return;
    this.employeeDetails.set(null);
    this.contactEmail = '';
    this.contactMobile = '';
    this.apiService.getLeaveEmployeeDetails(empNo).subscribe({
      next: details => {
        if (empNo !== this.getEffectiveEmpNo()) return;
        this.employeeDetails.set(details);
        this.contactEmail = details.email ?? '';
        this.contactMobile = details.mobile ?? '';
      },
      error: () => {
        if (empNo === this.getEffectiveEmpNo()) this.errorMsg.show('Could not load employee details.');
      }
    });
  }

  extensionOptions(): LeaveApply[] {
    return this.applications().filter(app => app.empNo === this.getEffectiveEmpNo()
      && app.leaveTypeId === this.selectedLeaveTypeId
      && app.approvalStatus === 'APPROVED' && app.toDate.slice(0, 10) < this.fromDate);
  }

  selectFile(input: HTMLInputElement): void {
    const file = input.files?.[0] ?? null;
    if (file && file.size > 5 * 1024 * 1024) {
      input.value = '';
      this.attachment = null;
      this.errorMsg.show('Choose an attachment up to 5 MB.');
      return;
    }
    this.attachment = file;
  }

  showRequestDetails(id: number): void {
    this.apiService.getLeaveRequestDetails(id).subscribe({
      next: details => this.requestDetails.set({ id, details }),
      error: () => this.errorMsg.show('Could not load leave request details.')
    });
  }

  downloadAttachment(id: number, name: string): void {
    this.apiService.getLeaveAttachment(id).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = name;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 60000);
      },
      error: () => this.errorMsg.show('Could not download the attachment.')
    });
  }

  loadBalances(): void {
    const request = ++this.balanceRequest;
    const empNo = this.getEffectiveEmpNo();
    const year = this.activeTab() === 'balance' ? this.selectedLeaveYear : Number(this.fromDate.slice(0, 4));
    if (!year) {
      this.balances.set([]);
      return;
    }
    this.apiService.getLeaveBalances(empNo, year).subscribe({
      next: (bals) => {
        if (request !== this.balanceRequest) return;
        this.balances.set(bals);
        this.isLoading.set(false);
        if (this.pendingOpenInitialModal) {
          this.pendingOpenInitialModal = false;
          this.openBalanceModal('INITIAL_SETUP');
        }
      },
      error: () => {
        if (request !== this.balanceRequest) return;
        this.balances.set([]);
        this.isLoading.set(false);
        this.pendingOpenInitialModal = false;
      }
    });
    this.loadAccrualLogs();
  }

  changeBalanceYear(event: Event): void {
    const input = event.target as HTMLInputElement;
    const year = input.valueAsNumber;
    if (!Number.isInteger(year) || year < 1900 || year > 9999) {
      input.value = String(this.selectedLeaveYear);
      return;
    }
    this.selectedLeaveYear = year;
    this.loadBalances();
  }

  private loadHolidayDates(): void {
    this.apiService.getLeaveHolidayDates().subscribe({
      next: dates => this.holidayDates.set(new Set(dates)),
      error: () => this.errorMsg.show('Could not load the holiday calendar.')
    });
  }

  loadAccrualLogs(): void {
    const empNo = this.getEffectiveEmpNo();
    this.apiService.getLeaveAccrualLogs(empNo).subscribe({
      next: (logs) => this.accrualLogs.set(logs || []),
      error: () => this.accrualLogs.set([])
    });
  }

  loadApplications(): void {
    const request = ++this.applicationsRequest;
    const empNo = this.getEffectiveEmpNo();
    this.apiService.getLeaveApplications(empNo).subscribe(apps => {
      if (request === this.applicationsRequest) this.applications.set(apps);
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
    const { days, weeklyHolidays, officialHolidays } = this.leaveDayCounts();
    const chargeable = days - weeklyHolidays - officialHolidays;
    return this.halfDayPeriod ? (days === 1 && chargeable === 1 ? 0.5 : 0) : chargeable;
  }

  leaveDayCounts(): { days: number; weeklyHolidays: number; officialHolidays: number } {
    const empty = { days: 0, weeklyHolidays: 0, officialHolidays: 0 };
    const holidays = this.holidayDates();
    const start = Date.parse(this.fromDate);
    const end = Date.parse(this.toDate);
    if (!holidays || !Number.isFinite(start) || !Number.isFinite(end) || end < start) return empty;
    const days = (end - start) / 86_400_000 + 1;
    const untilFriday = (5 - new Date(start).getUTCDay() + 7) % 7;
    return {
      days,
      weeklyHolidays: Math.floor((days + 6 - untilFriday) / 7),
      officialHolidays: [...holidays].filter(date => date >= this.fromDate && date <= this.toDate
        && new Date(date).getUTCDay() !== 5).length
    };
  }

  nearestWorkingDay(value: string, step: -1 | 1): string {
    const instant = Date.parse(value);
    if (!Number.isFinite(instant) || !this.holidayDates()) return '';
    const day = new Date(instant);
    do {
      day.setUTCDate(day.getUTCDate() + step);
    } while ([5, 6].includes(day.getUTCDay()) || this.holidayDates()?.has(day.toISOString().slice(0, 10)));
    return day.toISOString().slice(0, 10);
  }

  availableAtLeaveStart(): number | null {
    const type = this.selectedType();
    if (!type) return null;
    const balance = this.selectedLeaveBalance();
    if (type.leaveCode === 'ANNUAL') return balance?.balanceDays ?? 0;
    return type.maxDaysPerYear - (balance?.usedDays ?? 0) - (balance?.pendingDays ?? 0);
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
  onSubmitApplication(attachmentInput?: HTMLInputElement): void {
    if (this.submitting()) return;
    if (!this.selectedLeaveTypeId || !this.fromDate || !this.toDate || !this.reason.trim()) {
      this.errorMsg.show('Please fill in all required fields.');
      return;
    }

    if (this.toDate < this.fromDate) {
      this.errorMsg.show('To Date must be on or after From Date.');
      return;
    }
    if (this.halfDayPeriod && this.fromDate !== this.toDate) {
      this.errorMsg.show('A half-day leave request must start and end on the same date.');
      return;
    }
    if (this.isExtension && !this.extensionOf) {
      this.errorMsg.show('Select the approved leave to extend.');
      return;
    }
    const days = this.calculateDays();
    if (days <= 0) {
      this.errorMsg.show('Choose at least one day that is not a Friday or registered holiday.');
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
      isHalfDay: this.halfDayPeriod ? 'Y' : 'N',
      halfDayPeriod: this.halfDayPeriod || undefined,
      extensionOf: this.isExtension ? this.extensionOf ?? undefined : undefined,
      travellingAbroad: this.travellingAbroad,
      contactAddress: this.contactAddress.trim() || undefined,
      contactEmail: this.contactEmail.trim() || undefined,
      contactMobile: this.contactMobile.trim() || undefined,
      delegateEmpNo: this.delegateEmpNo || undefined,
      comments: this.comments.trim() || undefined,
      reason: this.reason.trim(),
      contactPhone: this.contactPhone ? this.contactPhone.trim() : undefined
    };

    this.submitting.set(true);
    this.apiService.applyLeave(payload, this.attachment).subscribe({
      next: (created) => {
        this.submitting.set(false);
        this.submittedDocumentNo = created.docNo ?? null;
        const docLabel = created?.docNo || created?.leaveAppId || '';
        this.successMsg.set(`Leave request ${docLabel ? '#' + docLabel + ' ' : ''}submitted successfully! Awaiting supervisor approval.`);
        this.errorMsg.clear();
        this.reason = '';
        this.comments = '';
        this.attachment = null;
        if (attachmentInput) attachmentInput.value = '';
        this.loadBalances();
        this.loadApplications();
        this.loadPendingApprovals();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMsg.show(err.error?.message || 'Error submitting leave request.');
      }
    });
  }

  // --- 2. 1-CLICK APPROVE & BALANCE DEDUCTION ---
  onApprove(appId: number, docNo?: number): void {
    const label = docNo || appId;
    this.apiService.approveLeave(appId, 'Approved by manager').subscribe({
      next: app => {
        this.successMsg.set(app.approvalStatus === 'PENDING'
          ? `Leave #${label} forwarded to the next approver.`
          : `Leave #${label} approved.`);
        this.errorMsg.clear();
        this.loadPendingApprovals();
        this.loadBalances();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.show(err.error?.message || 'Failed to approve leave application.');
      }
    });
  }

  async onCancelOwn(appId: number, docNo?: number): Promise<void> {
    const confirmed = await this.dialogService.confirm({
      title: 'Cancel Leave Request',
      message: `Cancel leave request #${docNo || appId}? The days held for it will be released.`,
      confirmText: 'Cancel Request',
      variant: 'warning'
    });
    if (!confirmed) return;
    this.apiService.cancelOwnLeave(appId).subscribe({
      next: () => {
        this.successMsg.set(`Leave #${docNo || appId} cancelled.`);
        this.errorMsg.clear();
        this.loadBalances();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: err => this.errorMsg.show(err.error?.message || 'Failed to cancel the leave application.')
    });
  }

  openRejectModal(appId: number, docNo?: number): void {
    this.rejectAppId = appId;
    this.rejectDocNo = docNo || appId;
    this.rejectComments = '';
    this.rejectModalError.clear();
    this.showRejectModal.set(true);
  }

  closeRejectModal(): void {
    this.showRejectModal.set(false);
    this.rejectAppId = null;
    this.rejectDocNo = null;
    this.rejectModalError.clear();
  }

  confirmReject(): void {
    if (!this.rejectAppId) return;
    if (!this.rejectComments || !this.rejectComments.trim()) {
      this.rejectModalError.show('Please enter a reason for rejection.');
      return;
    }

    const targetAppId = this.rejectAppId;
    const targetLabel = this.rejectDocNo || this.rejectAppId;
    const reasonText = this.rejectComments.trim();

    this.apiService.rejectLeave(targetAppId, reasonText).subscribe({
      next: () => {
        this.closeRejectModal();
        this.successMsg.set(this.language.message("Leave #{0} rejected.", targetLabel));
        this.errorMsg.clear();
        this.loadPendingApprovals();
        this.loadBalances();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.rejectModalError.show(err.error?.message || 'Failed to reject leave request.');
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
      leaveYear: this.selectedLeaveYear,
      openingBalance: existingAnnual ? existingAnnual.openingBalance : 0,
      entitledDays: existingAnnual ? existingAnnual.entitledDays : 30,
      accruedDays: existingAnnual ? existingAnnual.accruedDays : 0,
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
    const ent = this.isAnnualBalanceForm() ? 0 : Number(this.balanceForm.entitledDays || 0);
    const acc = Number(this.balanceForm.accruedDays || 0);
    const used = Number(this.balanceForm.usedDays || 0);
    return Math.round((open + ent + acc - used) * 100) / 100;
  }

  isAnnualBalanceForm(): boolean {
    const selectedType = this.leaveTypes().find(t => t.leaveTypeId === Number(this.balanceForm.leaveTypeId));
    return !selectedType || selectedType.leaveCode.toUpperCase() === 'ANNUAL';
  }

  getModalUsableLeave(): number {
    const raw = this.getModalRawLeave();
    if (this.isAnnualBalanceForm()) {
      return Math.min(90, Math.max(0, raw));
    }
    return Math.max(0, raw);
  }

  getModalIgnoredAbove90(): number {
    const raw = this.getModalRawLeave();
    if (this.isAnnualBalanceForm()) {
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
        this.errorMsg.clear();
        this.loadBalances();
        setTimeout(() => this.successMsg.set(''), 6000);
      },
      error: (err) => {
        this.errorMsg.show(err.error?.message || 'Failed to save leave balance.');
      }
    });
  }

  saveAccrualRate(): void {
    const rate = this.accrualRateDraft;
    if (this.savingAccrualRate() || this.isAccruing() || !this.authService.isFullAdmin()) return;
    if (rate === null || rate < 0.01 || rate > 90 || Number(rate.toFixed(2)) !== rate) {
      this.errorMsg.show('Enter monthly accrual days between 0.01 and 90 with up to two decimals.');
      return;
    }
    const annualId = this.annualLeaveType()?.leaveTypeId;
    this.savingAccrualRate.set(true);
    this.errorMsg.clear();
    this.successMsg.set('');
    this.apiService.updateAnnualAccrualRate(rate).subscribe({
      next: result => {
        this.savingAccrualRate.set(false);
        this.accrualRateDraft = result.monthlyAccrualDays;
        this.leaveTypes.update(types => types.map(type => type.leaveTypeId === annualId
          ? { ...type, monthlyAccrualDays: result.monthlyAccrualDays } : type));
        this.successMsg.set('Monthly accrual rate saved.');
      },
      error: error => {
        this.savingAccrualRate.set(false);
        this.errorMsg.show(error.error?.message || 'Could not save the monthly accrual rate.');
      }
    });
  }

  async onRunMonthlyAccrual(): Promise<void> {
    if (this.isAccruing() || this.savingAccrualRate() || !this.authService.isFullAdmin()) return;
    const month = this.accrualMonth;
    if (!/^[0-9]{4}-(0[1-9]|1[0-2])$/.test(month) || month > this.currentAccrualMonth) {
      this.errorMsg.show('Choose the current month or a past month.');
      return;
    }
    const confirmed = await this.dialogService.confirm({
      title: 'Run Monthly Leave Accrual',
      message: this.language.message('Post Annual Leave accrual for {0} to eligible employees?', month),
      confirmText: 'Run Accrual',
      variant: 'warning'
    });
    if (!confirmed || this.isAccruing() || this.savingAccrualRate()) return;
    this.isAccruing.set(true);
    this.successMsg.set('');
    this.errorMsg.clear();
    this.apiService.runMonthlyLeaveAccrual(month).subscribe({
      next: (res) => {
        this.isAccruing.set(false);
        this.successMsg.set(res?.message || 'Monthly accrual completed.');
        this.errorMsg.clear();
        this.loadBalances();
        setTimeout(() => this.successMsg.set(''), 6000);
      },
      error: (err) => {
        this.isAccruing.set(false);
        this.errorMsg.show(err.error?.message || 'Failed to run monthly accrual.');
      }
    });
  }

  // --- 4. LEAVE RESUMPTION & RESUMPTION APPROVAL ---
  openResumptionModal(app: LeaveApply): void {
    this.resumptionApp = app;
    const todayIso = toLocalIso(new Date());
    const start = app.fromDate.slice(0, 10);
    const end = app.toDate.slice(0, 10);
    const expected = app.isHalfDay === 'Y' && app.halfDayPeriod === 'AM'
      ? end : this.nearestWorkingDay(end, 1);
    this.resumptionDate = todayIso < start ? expected || start : todayIso;
    this.resumptionRemarks = 'Duty resumed on schedule';
    this.showResumptionModal.set(true);
  }

  closeResumptionModal(): void {
    this.showResumptionModal.set(false);
    this.resumptionApp = null;
  }

  submitResumption(): void {
    if (!this.resumptionApp?.leaveAppId) return;

    const start = this.resumptionApp.fromDate.slice(0, 10);
    if (!this.resumptionDate || this.resumptionDate < start) {
      this.errorMsg.show(this.language.message("Resumption date cannot be earlier than leave From Date ({0}).", start));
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
        this.successMsg.set(this.language.message("Resumption request submitted for Leave #{0}! Awaiting approval.", docLabel));
        this.errorMsg.clear();
        this.loadApplications();
        this.loadPendingResumptions();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.show(err.error?.message || 'Failed to submit resumption.');
      }
    });
  }

  onApproveResumption(appId: number, docNo?: number): void {
    const label = docNo || appId;
    this.apiService.approveResumption(appId, 'Resumption approved by supervisor').subscribe({
      next: app => {
        this.successMsg.set(app.resumptionStatus === 'PENDING'
          ? `Resumption for leave #${label} forwarded to the next approver.`
          : `Duty resumption approved for leave #${label}.`);
        this.errorMsg.clear();
        this.loadPendingResumptions();
        this.loadBalances();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.show(err.error?.message || 'Failed to approve resumption.');
      }
    });
  }

  onRejectResumption(appId: number, docNo?: number): void {
    const label = docNo || appId;
    this.apiService.rejectResumption(appId, 'Resumption rejected by supervisor').subscribe({
      next: () => {
        this.successMsg.set(this.language.message("Resumption rejected for Leave #{0}.", label));
        this.errorMsg.clear();
        this.loadPendingResumptions();
        this.loadApplications();
        setTimeout(() => this.successMsg.set(''), 5000);
      },
      error: (err) => {
        this.errorMsg.show(err.error?.message || 'Failed to reject resumption.');
      }
    });
  }

  // --- 5. PRINT SLIP ---
  printLeaveSlip(appId: number, resumption = false): void {
    this.apiService.getLeavePrintPdf(appId, resumption).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.target = '_blank';
        a.click();
        setTimeout(() => window.URL.revokeObjectURL(url), 60000);
      },
      error: () => {
        this.errorMsg.show('Could not generate PDF leave slip.');
      }
    });
  }
}
