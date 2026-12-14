import { SuccessToastService } from '../../core/services/success-toast.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { isoToDisplay, toLocalIso } from '../../core/date/date-format';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, OnInit, computed, signal, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { firstValueFrom, forkJoin, of } from 'rxjs';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DialogService } from '../../core/services/dialog.service';
import {
  LeaveType,
  ApplicationLeaveType,
  LeaveEmployeeDetails,
  LeaveRequestDetails,
  LeaveApprovalWorkflow,
  LeaveRequestApprovalStep,
  LeaveBalance,
  LeaveBalanceRequest,
  LeaveBalanceMovement,
  LeaveAccrualLog,
  LeaveAccrualSchedule,
  LeaveApply,
  LeaveResumptionRequest,
  Employee
} from '../../core/models/models';

type LeaveTab = 'apply' | 'balance' | 'approve' | 'history';
interface RequestApprovalChain {
  type: LeaveApprovalWorkflow;
  docNo: number;
  steps: LeaveRequestApprovalStep[] | null;
}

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
  private readonly kuwaitDate = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kuwait', year: 'numeric', month: '2-digit', day: '2-digit'
  });
  readonly currentAccrualMonth = this.kuwaitDate.format(this.today).slice(0, 7);
  accrualMonth = this.currentAccrualMonth;
  activeTab = signal<LeaveTab>('apply');
  isLoading = signal<boolean>(false);
  savingAccrualRate = signal(false);
  accrualRateDraft: number | null = null;
  accrualSchedule = signal<LeaveAccrualSchedule | null>(null);
  private readonly successToast = inject(SuccessToastService);
  private readonly errorMsg = createErrorToast();

  leaveTypes = signal<LeaveType[]>([]);
  applicationLeaveTypes = signal<ApplicationLeaveType[]>([]);
  annualLeaveType = computed(() => this.leaveTypes()
    .filter(type => type.leaveCode.toUpperCase() === 'ANNUAL')
    .sort((first, second) => first.leaveTypeId - second.leaveTypeId)[0]);
  private readonly leaveTypeCatalogLoaded = signal(false);
  private balanceRequest = 0;
  private movementRequest = 0;
  readonly balanceMovements = signal<LeaveBalanceMovement[]>([]);
  readonly balanceMovementsState = signal<'loading' | 'ready' | 'error'>('loading');
  private applicationsRequest = 0;
  private employeeDetailsRequest = 0;
  private latestRequestDetails = 0;
  private pendingEmployeeDetails = '';
  holidayDates = signal<ReadonlySet<string> | null>(null);
  balances = signal<LeaveBalance[]>([]);
  private readonly previousBalances = signal<LeaveBalance[] | null>(null);
  private logRequest = 0;
  private editorRequest = 0;
  editorReady = signal(false);
  editorBalance = signal<LeaveBalance | null>(null);
  priorClosing = signal<number | null>(null);
  accrualState = signal<'loading' | 'ready' | 'error'>('loading');
  accrualLogs = signal<LeaveAccrualLog[]>([]);
  applications = signal<LeaveApply[]>([]);
  readonly showUpcomingLeave = signal(false);
  readonly upcomingLeave = computed(() => {
    const today = this.kuwaitDate.format(new Date());
    return this.applications()
      .filter(app => app.empNo === this.getEffectiveEmpNo()
        && app.fromDate.slice(0, 10) >= today
        && (app.status == null || app.status === 'A')
        && (app.approvalStatus === 'PENDING' || app.approvalStatus === 'APPROVED'))
      .sort((first, second) => first.fromDate.localeCompare(second.fromDate));
  });
  pendingApprovals = signal<LeaveApply[]>([]);
  pendingResumptions = signal<LeaveApply[]>([]);
  employees = signal<Employee[]>([]);
  // Apply Form Model
  selectedEmpNo = '';
  selectedLeaveTypeId: number | null = null;
  selectedLeaveYear = Number(this.currentAccrualMonth.slice(0, 4));
  fromDate = toLocalIso(new Date());
  toDate = toLocalIso(new Date());
  reason = '';
  contactPhone = '';
  employeeDetails = signal<LeaveEmployeeDetails | null>(null);
  requestDetails = signal<{ id: number; details: LeaveRequestDetails } | null>(null);
  readonly requestApprovalChain = signal<RequestApprovalChain | null>(null);
  readonly nextRequestApprovalLevel = computed(() => {
    const steps = this.requestApprovalChain()?.steps;
    return steps?.some(step => step.status === 'PENDING')
      ? steps.find(step => step.status === 'WAITING')?.level : undefined;
  });
  travellingAbroad = false;
  contactAddress = '';
  contactEmail = '';
  comments = '';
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
      const detailsId = Number(params['requestDetails']);
      const hasDetails = Number.isSafeInteger(detailsId) && detailsId > 0;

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

      if (hasDetails || actionParam === 'initial-setup' || actionParam === 'monthly-accrual') {
        void this.router.navigate([], {
          relativeTo: this.route,
          queryParams: { action: null, requestDetails: null },
          queryParamsHandling: 'merge',
          replaceUrl: true
        });
      }
      if (hasDetails) {
        this.showRequestDetails(detailsId);
        return;
      }
      if (actionParam === 'initial-setup' || actionParam === 'monthly-accrual') {
        if (!this.authService.isFullAdmin()) return;

        if (actionParam === 'initial-setup') {
          if (this.balances().length > 0 && !this.isLoading()) {
            this.openBalanceModal('INITIAL_SETUP');
          } else {
            this.pendingOpenInitialModal = true;
          }
        } else {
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
    const previousTab = this.activeTab();
    this.activeTab.set(tab);
    if (tab !== 'apply') this.showUpcomingLeave.set(false);
    if (tab !== previousTab) this.requestApprovalChain.set(null);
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
      if (previousTab !== 'apply') this.loadApplications();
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

  changeFromDate(date: string): void {
    if (this.fromDate.slice(0, 4) !== date.slice(0, 4)) this.balances.set([]);
    this.fromDate = date;
    this.loadBalances();
  }

  changeApplyEmployee(empNo: string): void {
    this.selectedEmpNo = empNo;
    this.showUpcomingLeave.set(false);
    this.contactPhone = '';
    this.contactAddress = '';
    this.travellingAbroad = false;
    this.balances.set([]);
    this.applications.set([]);
    this.loadEmployeeDetails();
    this.loadBalances();
    this.loadApplications();
  }

  private loadEmployeeDetails(): void {
    const empNo = this.getEffectiveEmpNo();
    if (!empNo || this.employeeDetails()?.empNo === empNo || this.pendingEmployeeDetails === empNo) return;
    if (this.authService.isAdmin() && !this.employees().some(employee => employee.empNo === empNo)) return;
    const request = ++this.employeeDetailsRequest;
    this.pendingEmployeeDetails = empNo;
    this.employeeDetails.set(null);
    this.contactEmail = '';
    this.contactPhone = '';
    this.apiService.getLeaveEmployeeDetails(empNo).subscribe({
      next: details => {
        if (request !== this.employeeDetailsRequest) return;
        this.pendingEmployeeDetails = '';
        if (empNo !== this.getEffectiveEmpNo()) return;
        this.employeeDetails.set(details);
        this.contactEmail = details.email ?? '';
        this.contactPhone = details.mobile ?? '';
      },
      error: error => {
        if (request !== this.employeeDetailsRequest) return;
        this.pendingEmployeeDetails = '';
        if (empNo !== this.getEffectiveEmpNo() || this.activeTab() !== 'apply') return;
        this.errorMsg.show(error.status === 404 && this.authService.isEmployee()
          ? 'No employee record is linked to this account.' : 'Could not load employee details.');
      }
    });
  }

  showRequestDetails(id: number): void {
    const request = ++this.latestRequestDetails;
    this.apiService.getLeaveRequestDetails(id).subscribe({
      next: details => {
        if (request === this.latestRequestDetails) this.requestDetails.set({ id, details });
      },
      error: () => {
        if (request === this.latestRequestDetails) this.errorMsg.show('Could not load leave request details.');
      }
    });
  }

  canTrackOwnRequest(app: LeaveApply): boolean {
    return this.authService.isFullAdmin()
      || app.empNo.toLowerCase() === this.authService.currentUser()?.empNo?.toLowerCase();
  }

  showRequestApprovalChain(app: LeaveApply, type: LeaveApprovalWorkflow): void {
    if (!app.leaveAppId || !(this.authService.isAdmin() || this.canTrackOwnRequest(app))) return;
    const request: RequestApprovalChain = { type, docNo: app.docNo ?? app.leaveAppId, steps: null };
    this.requestApprovalChain.set(request);
    this.apiService.getLeaveRequestApprovalChain(app.leaveAppId, type).subscribe({
      next: steps => {
        if (this.requestApprovalChain() === request) this.requestApprovalChain.set({ ...request, steps });
      },
      error: () => {
        if (this.requestApprovalChain() !== request) return;
        this.requestApprovalChain.set(null);
        this.errorMsg.show('Could not load the approval chain.');
      }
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
    this.balances.set([]);
    this.previousBalances.set(null);
    if (!year || !empNo) {
      this.isLoading.set(false);
      return;
    }
    this.isLoading.set(true);
    forkJoin({
      current: this.apiService.getLeaveBalances(empNo, year),
      previous: this.activeTab() === 'apply' ? this.apiService.getLeaveBalances(empNo, year - 1) : of([])
    }).subscribe({
      next: ({ current, previous }) => {
        if (request !== this.balanceRequest) return;
        this.previousBalances.set(previous);
        this.balances.set(current);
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
        this.errorMsg.show('Could not load the selected balance.');
        this.pendingOpenInitialModal = false;
      }
    });
    if (this.activeTab() === 'balance') this.loadAccrualLogs();
    if (this.activeTab() === 'balance') this.loadBalanceMovements(empNo, year);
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

  private loadBalanceMovements(empNo: string, year: number): void {
    const request = ++this.movementRequest;
    this.balanceMovements.set([]);
    this.balanceMovementsState.set('loading');
    this.apiService.getLeaveBalanceHistory(empNo, year).subscribe({
      next: movements => {
        if (request !== this.movementRequest) return;
        this.balanceMovements.set(movements);
        this.balanceMovementsState.set('ready');
      },
      error: () => {
        if (request === this.movementRequest) this.balanceMovementsState.set('error');
      }
    });
  }

  loadAccrualLogs(): void {
    const request = ++this.logRequest;
    this.accrualLogs.set([]);
    this.accrualState.set('loading');
    this.apiService.getLeaveAccrualLogs(this.getEffectiveEmpNo(), this.selectedLeaveYear).subscribe({
      next: logs => {
        if (request !== this.logRequest) return;
        this.accrualLogs.set(logs);
        this.accrualState.set('ready');
      },
      error: () => {
        if (request === this.logRequest) this.accrualState.set('error');
      }
    });
  }

  logChange(log: LeaveAccrualLog): number {
    return log.accrualType === 'MONTHLY_ACCRUAL' ? log.daysAdded :
      Math.round((log.balanceAfter - log.balanceBefore) * 100) / 100;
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
    return days - weeklyHolidays - officialHolidays;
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
    if (balance) return balance.balanceDays;
    const previous = this.previousBalances();
    if (previous === null) return null;
    if (type.leaveCode !== 'ANNUAL') return type.maxDaysPerYear;
    const closing = previous.find(row => row.leaveTypeId === type.leaveTypeId)?.balanceDays ?? 0;
    return Math.max(0, closing);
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
  async onSubmitApplication(): Promise<void> {
    if (this.submitting()) return;
    if (!this.selectedLeaveTypeId || !this.fromDate || !this.toDate || !this.reason.trim()) {
      this.errorMsg.show('Please fill in all required fields.');
      return;
    }

    if (this.toDate < this.fromDate) {
      this.errorMsg.show('To Date must be on or after From Date.');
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
      isHalfDay: 'N',
      travellingAbroad: this.travellingAbroad,
      contactAddress: this.contactAddress.trim() || undefined,
      contactEmail: this.contactEmail.trim() || undefined,
      comments: this.comments.trim() || undefined,
      reason: this.reason.trim(),
      contactPhone: this.contactPhone ? this.contactPhone.trim() : undefined
    };

    if (!await this.dialogService.confirmChange('submit', 'Submit this leave application?')) return;
    this.submitting.set(true);
    this.apiService.applyLeave(payload).subscribe({
      next: (created) => {
        this.submitting.set(false);
        const docLabel = created?.docNo || created?.leaveAppId || '';
        this.successToast.show(`Leave request ${docLabel ? '#' + docLabel + ' ' : ''}submitted successfully! Awaiting supervisor approval.`);
        this.errorMsg.clear();
        if (this.getEffectiveEmpNo() === effectiveEmpNo) this.resetApplicationDraft();
        this.loadBalances();
        this.loadApplications();
        this.loadPendingApprovals();

      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMsg.show(err.error?.message || 'Error submitting leave request.');
      }
    });
  }

  private resetApplicationDraft(): void {
    const today = toLocalIso(new Date());
    this.selectedLeaveTypeId = this.applicationLeaveTypes()[0]?.leaveTypeId ?? null;
    this.fromDate = today;
    this.toDate = today;
    this.reason = '';
    this.travellingAbroad = false;
    this.contactAddress = '';
    this.contactEmail = this.employeeDetails()?.email ?? '';
    this.contactPhone = this.employeeDetails()?.mobile ?? '';
    this.comments = '';
  }

  // --- 2. 1-CLICK APPROVE & BALANCE DEDUCTION ---
  readonly checkingImpact = signal(false);

  async onApprove(appId: number, docNo?: number): Promise<void> {
    if (this.checkingImpact()) return;
    const label = docNo || appId;
    let summary = '';
    this.checkingImpact.set(true);
    try {
      const impact = await firstValueFrom(this.apiService.staffingImpact(appId));
      if (impact.lowest !== null) {
        summary = this.language.message('Lowest staffing if approved {0} · Minimum {1} · Overlapping workdays {2}.',
          impact.lowest, impact.minimum, impact.overlaps);
        if (impact.shortages.length) {
          const dates = impact.shortages.slice(0, 4).map(day => isoToDisplay(day)).join(', ');
          summary += ' ' + this.language.message('Below minimum on {0} days ({1}).', impact.shortages.length,
            dates + (impact.shortages.length > 4 ? '…' : ''));
        }
      }
    } catch {
      summary = this.language.translate('Staffing could not be checked. Verify team coverage before approving.');
    } finally {
      this.checkingImpact.set(false);
    }
    const comment = await this.dialogService.confirmDecision('approve',
      [summary, this.language.message('Approve leave request #{0}?', label)].filter(Boolean).join(' '));
    if (comment === null) return;
    this.apiService.approveLeave(appId, comment).subscribe({
      next: app => {
        this.successToast.show(app.approvalStatus === 'PENDING'
          ? `Leave #${label} forwarded to the next approver.`
          : `Leave #${label} approved.`);
        this.errorMsg.clear();
        this.loadPendingApprovals();
        this.loadBalances();
        this.loadApplications();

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
        this.successToast.show(`Leave #${docNo || appId} cancelled.`);
        this.errorMsg.clear();
        this.loadBalances();
        this.loadApplications();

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
        this.successToast.show(this.language.message("Leave #{0} rejected.", targetLabel));
        this.errorMsg.clear();
        this.loadPendingApprovals();
        this.loadBalances();
        this.loadApplications();

      },
      error: (err) => {
        this.rejectModalError.show(err.error?.message || 'Failed to reject leave request.');
      }
    });
  }

  // --- 3. INITIAL EMPLOYEE LEAVE SETUP / ADJUST LEAVE BALANCE & KUWAIT LABOUR LAW ---
  openBalanceModal(mode: 'INITIAL_SETUP' | 'MANUAL_ADJUST' = 'INITIAL_SETUP'): void {
    if (!this.authService.isFullAdmin()) return;
    this.balanceForm = {
      empNo: this.getEffectiveEmpNo(),
      leaveTypeId: this.annualLeaveType()?.leaveTypeId ?? this.leaveTypes()[0]?.leaveTypeId,
      leaveYear: this.selectedLeaveYear, setupType: mode
    };
    this.showBalanceModal.set(true);
    this.reloadEditor();
  }

  reloadEditor(): void {
    const request = ++this.editorRequest;
    const { empNo, leaveTypeId, leaveYear } = this.balanceForm;
    const type = this.leaveTypes().find(t => t.leaveTypeId === leaveTypeId);
    this.editorReady.set(false);
    this.editorBalance.set(null);
    this.priorClosing.set(null);
    this.balanceForm = { empNo, leaveTypeId, leaveYear };
    if (!empNo || !type || !Number.isInteger(leaveYear) || leaveYear < 1900 || leaveYear > 9999) return;
    forkJoin({
      current: this.apiService.getLeaveBalances(empNo, leaveYear),
      previous: this.apiService.getLeaveBalances(empNo, leaveYear - 1)
    }).subscribe({
      next: ({ current, previous }) => {
        if (request !== this.editorRequest) return;
        const balance = current.find(row => row.leaveTypeId === leaveTypeId);
        const prior = previous.find(row => row.leaveTypeId === leaveTypeId);
        const opening = type.leaveCode === 'ANNUAL' && prior ? Math.max(0, prior.balanceDays) : null;
        this.priorClosing.set(opening);
        this.editorBalance.set(balance ?? null);
        this.balanceForm = {
          empNo, leaveTypeId, leaveYear, expectedVersion: balance?.version ?? -1,
          openingBalance: balance?.openingBalance ?? opening ?? 0,
          entitledDays: type.maxDaysPerYear,
          accruedDays: balance?.accruedDays ?? 0, usedDays: balance?.usedDays ?? 0,
          setupType: balance ? 'MANUAL_ADJUST' : 'INITIAL_SETUP', remarks: ''
        };
        this.editorReady.set(true);
      },
      error: () => {
        if (request === this.editorRequest) this.errorMsg.show('Could not load the selected balance.');
      }
    });
  }

  closeBalanceModal(): void {
    ++this.editorRequest;
    this.editorReady.set(false);
    this.showBalanceModal.set(false);
  }

  getModalRawLeave(): number {
    const open = Number(this.balanceForm.openingBalance || 0);
    const ent = this.isAnnualBalanceForm() ? 0 : Number(this.balanceForm.entitledDays || 0);
    const acc = Number(this.balanceForm.accruedDays || 0);
    const used = Number(this.balanceForm.usedDays || 0);
    return Math.round(((this.isAnnualBalanceForm() ? open + acc : ent) - used) * 100) / 100;
  }

  isAnnualBalanceForm(): boolean {
    const selectedType = this.leaveTypes().find(t => t.leaveTypeId === Number(this.balanceForm.leaveTypeId));
    return !selectedType || selectedType.leaveCode.toUpperCase() === 'ANNUAL';
  }

  getModalUsableLeave(): number {
    const raw = this.getModalRawLeave();
    const pool = this.isAnnualBalanceForm() ? Math.min(90, raw) : raw;
    return Math.round((pool - (this.editorBalance()?.pendingDays ?? 0)) * 100) / 100;
  }

  getModalIgnoredAbove90(): number {
    const raw = this.getModalRawLeave();
    if (this.isAnnualBalanceForm()) {
      return raw > 90 ? Math.round((raw - 90) * 100) / 100 : 0;
    }
    return 0;
  }

  async saveBalance(): Promise<void> {
    if (!this.authService.isFullAdmin() || !this.editorReady()) return;
    const payload = { ...this.balanceForm };
    const targetEmp = payload.empNo;
    const ignored = this.getModalIgnoredAbove90();
    const change = this.language.message('Employee #{0} · {1} · {2} · Available days {3} → {4}. Save?',
      targetEmp, this.leaveTypes().find(t => t.leaveTypeId === payload.leaveTypeId)?.leaveName ?? '',
      String(payload.leaveYear), String(this.editorBalance()?.balanceDays ?? '—'), String(this.getModalUsableLeave()));
    const request = this.editorRequest;
    if (!await this.dialogService.confirmChange('update', change) || request !== this.editorRequest) return;
    this.editorReady.set(false);
    this.apiService.saveLeaveBalance(payload).subscribe({
      next: () => {
        const capNote = ignored > 0
          ? ` (Capped at 90 days per Kuwait Labour Law; ${ignored} excess days ignored & tracked)`
          : '';
        this.successToast.show(`Initial / Updated leave balance saved for Employee #${targetEmp}!${capNote}`);
        if (request !== this.editorRequest) return;
        this.closeBalanceModal();
        this.selectedEmpNo = targetEmp;
        this.selectedLeaveYear = payload.leaveYear;
        this.errorMsg.clear();
        this.loadBalances();
        this.loadApplications();
      },
      error: (err) => {
        if (request === this.editorRequest) this.editorReady.set(true);
        this.errorMsg.show(err.error?.message || 'Failed to save leave balance.');
      }
    });
  }

  async saveAccrualRate(): Promise<void> {
    const rate = this.accrualRateDraft;
    if (this.savingAccrualRate() || !this.authService.isFullAdmin()) return;
    if (rate === null || rate < 0.01 || rate > 90 || Number(rate.toFixed(2)) !== rate) {
      this.errorMsg.show('Enter monthly accrual days between 0.01 and 90 with up to two decimals.');
      return;
    }
    const annualId = this.annualLeaveType()?.leaveTypeId;
    if (!await this.dialogService.confirmChange('update', 'Save the new monthly accrual rate?')) return;
    this.savingAccrualRate.set(true);
    this.errorMsg.clear();
    this.apiService.updateAnnualAccrualRate(rate).subscribe({
      next: result => {
        this.savingAccrualRate.set(false);
        this.accrualRateDraft = result.monthlyAccrualDays;
        this.leaveTypes.update(types => types.map(type => type.leaveTypeId === annualId
          ? { ...type, monthlyAccrualDays: result.monthlyAccrualDays } : type));
        this.successToast.show('Monthly accrual rate saved.');
      },
      error: error => {
        this.savingAccrualRate.set(false);
        this.errorMsg.show(error.error?.message || 'Could not save the monthly accrual rate.');
      }
    });
  }

  onRunMonthlyAccrual(): void {
    if (!this.authService.isFullAdmin() || this.savingAccrualRate()) return;
    const month = this.accrualMonth;
    if (!/^[0-9]{4}-(0[1-9]|1[0-2])$/.test(month) || month > this.currentAccrualMonth) {
      this.errorMsg.show('Choose the current month or a past month.');
      return;
    }
    void this.router.navigate(['/accrual-monitor'], { queryParams: { month } });
  }

  // --- 4. LEAVE RESUMPTION & RESUMPTION APPROVAL ---
  kuwaitToday(): string {
    return this.kuwaitDate.format(new Date());
  }

  openResumptionModal(app: LeaveApply): void {
    if (app.fromDate.slice(0, 10) > this.kuwaitToday()) return;
    this.resumptionApp = app;
    this.resumptionDate = this.kuwaitToday();
    this.resumptionRemarks = 'Duty resumed on schedule';
    this.showResumptionModal.set(true);
  }

  closeResumptionModal(): void {
    this.showResumptionModal.set(false);
    this.resumptionApp = null;
  }

  async submitResumption(): Promise<void> {
    if (!this.resumptionApp?.leaveAppId) return;

    const start = this.resumptionApp.fromDate.slice(0, 10);
    if (!this.resumptionDate || this.resumptionDate < start) {
      this.errorMsg.show(this.language.message("Resumption date cannot be earlier than leave From Date ({0}).", start));
      return;
    }

    if (this.resumptionDate > this.kuwaitToday()) {
      this.errorMsg.show('Resumption date cannot be in the future.');
      return;
    }
    const appId = this.resumptionApp.leaveAppId;
    const docLabel = this.resumptionApp.docNo || this.resumptionApp.leaveAppId;

    const req: LeaveResumptionRequest = {
      resumptionDate: this.resumptionDate,
      remarks: this.resumptionRemarks
    };

    if (!await this.dialogService.confirmChange('submit', this.language.message('Submit the return-to-duty request for leave #{0}?', docLabel))) return;
    this.apiService.submitLeaveResumption(appId, req).subscribe({
      next: () => {
        this.closeResumptionModal();
        this.successToast.show(this.language.message("Resumption request submitted for Leave #{0}! Awaiting approval.", docLabel));
        this.errorMsg.clear();
        this.loadApplications();
        this.loadPendingResumptions();

      },
      error: (err) => {
        this.errorMsg.show(err.error?.message || 'Failed to submit resumption.');
      }
    });
  }

  async onApproveResumption(appId: number, docNo?: number): Promise<void> {
    const label = docNo || appId;
    const comment = await this.dialogService.confirmDecision('approve', this.language.message('Approve the return-to-duty request for leave #{0}?', label));
    if (comment === null) return;
    this.apiService.approveResumption(appId, comment).subscribe({
      next: app => {
        this.successToast.show(app.resumptionStatus === 'PENDING'
          ? `Resumption for leave #${label} forwarded to the next approver.`
          : `Duty resumption approved for leave #${label}.`);
        this.errorMsg.clear();
        this.loadPendingResumptions();
        this.loadBalances();
        this.loadApplications();

      },
      error: (err) => {
        this.errorMsg.show(err.error?.message || 'Failed to approve resumption.');
      }
    });
  }

  async onRejectResumption(appId: number, docNo?: number): Promise<void> {
    const label = docNo || appId;
    const comment = await this.dialogService.confirmDecision('reject', this.language.message('Reject the return-to-duty request for leave #{0}?', label));
    if (comment === null) return;
    this.apiService.rejectResumption(appId, comment).subscribe({
      next: () => {
        this.successToast.show(this.language.message("Resumption rejected for Leave #{0}.", label));
        this.errorMsg.clear();
        this.loadPendingResumptions();
        this.loadApplications();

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
