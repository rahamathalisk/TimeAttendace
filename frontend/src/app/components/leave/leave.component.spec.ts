import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, Subject } from 'rxjs';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { LeaveAccrualLog, LeaveBalance, LeaveType } from '../../core/models/models';
import { LeaveComponent } from './leave.component';

describe('Leave balance selection', () => {
  function create(api: Partial<ApiService>) {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: ApiService, useValue: api },
        { provide: AuthService, useValue: { isEmployee: () => false, isFullAdmin: () => true } }
      ]
    });
    const page = TestBed.createComponent(LeaveComponent).componentInstance;
    page.selectedEmpNo = 'A';
    page.selectedLeaveYear = 2026;
    page.leaveTypes.set([{ leaveCode: 'ANNUAL', leaveTypeId: 1, maxDaysPerYear: 30 } as LeaveType]);
    return page;
  }

  it('ignores a late reply after changing employee and resets the version for a new year', () => {
    const first = new Subject<LeaveBalance[]>();
    const second = new Subject<LeaveBalance[]>();
    const page = create({
      getLeaveBalances: (emp, year) => year !== 2026 ? of([]) : emp === 'A' ? first : second
    });
    page.openBalanceModal();
    page.balanceForm.empNo = 'B';
    page.reloadEditor();
    expect(page.editorReady()).toBe(false);
    expect(page.balanceForm.openingBalance).toBeUndefined();
    second.next([{ leaveTypeId: 1, openingBalance: 5, version: 3 } as LeaveBalance]);
    second.complete();
    first.next([{ leaveTypeId: 1, openingBalance: 20, version: 1 } as LeaveBalance]);
    first.complete();
    expect(page.editorReady()).toBe(true);
    expect(page.balanceForm).toMatchObject({ empNo: 'B', openingBalance: 5, expectedVersion: 3 });
    page.balanceForm.leaveYear = 2025;
    page.reloadEditor();
    expect(page.balanceForm).toMatchObject({ empNo: 'B', openingBalance: 0, expectedVersion: -1 });
  });

  it('previews a positive annual closing balance until the next year has its own row', () => {
    const page = create({
      getLeaveBalances: (_, year) => of(year === 2026 ? [{ leaveTypeId: 1, balanceDays: 17 } as LeaveBalance] : [])
    });
    page.applicationLeaveTypes.set(page.leaveTypes());
    page.selectedLeaveTypeId = 1;
    page.changeFromDate('2027-01-01');
    expect(page.availableAtLeaveStart()).toBe(17);
    expect(page.selectedLeaveBalance()).toBeUndefined();
    page.changeFromDate('2026-01-01');
    expect(page.availableAtLeaveStart()).toBe(17);
  });

  it('retains the selected log after a stale failure and distinguishes errors from empty results', () => {
    const first = new Subject<LeaveAccrualLog[]>();
    const second = new Subject<LeaveAccrualLog[]>();
    const page = create({
      getLeaveAccrualLogs: (emp, year) => emp === 'A' ? first : year === 2026 ? of([]) : second
    });
    page.loadAccrualLogs();
    page.selectedEmpNo = 'B';
    page.loadAccrualLogs();
    first.error(new Error());
    expect(page.accrualState()).toBe('ready');
    page.selectedLeaveYear = 2025;
    page.loadAccrualLogs();
    second.error(new Error());
    expect(page.accrualState()).toBe('error');
    expect(page.logChange({ accrualType: 'MANUAL_ADJUST', daysAdded: 15,
      balanceBefore: 20, balanceAfter: 15 } as LeaveAccrualLog)).toBe(-5);
  });
});
