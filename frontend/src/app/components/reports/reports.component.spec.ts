import { TestBed } from '@angular/core/testing';
import { of, Subject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AttendanceReport } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { ReportsComponent } from './reports.component';

const totals = { scheduled: 0, attended: 0, late: 0, authorized: 0, shortage: 0 };
const report: AttendanceReport = {
  type: 'DETAIL',
  from: '2026-12-01',
  to: '2026-12-31',
  totals,
  employees: [
    { employee: { id: 1, number: '1', name: 'First' }, days: [], totals },
    { employee: { id: 2, number: '2', name: 'Second' }, days: [], totals }
  ]
};

describe('Reports automatic refresh', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  function openReport() {
    const getAttendanceReport = vi.fn().mockReturnValue(of(report));
    TestBed.configureTestingModule({
      imports: [ReportsComponent],
      providers: [
        { provide: ApiService, useValue: { getAttendanceReport } },
        { provide: AuthService, useValue: { isEmployee: () => false, isAdmin: () => false, isManager: () => false } }
      ]
    }).overrideComponent(ReportsComponent, { set: { template: '' } });
    const fixture = TestBed.createComponent(ReportsComponent);
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance, getAttendanceReport };
  }

  it('keeps the report and selected employee while fetching, without overlapping requests', () => {
    const { component, getAttendanceReport } = openReport();
    component.selectedReportEmployeeId.set(2);
    const pending = new Subject<AttendanceReport>();
    getAttendanceReport.mockReturnValueOnce(pending);

    vi.advanceTimersByTime(30_000);
    expect(getAttendanceReport).toHaveBeenCalledTimes(2);
    expect(getAttendanceReport.mock.calls[1]).toEqual(getAttendanceReport.mock.calls[0]);
    expect(component.report()).toBe(report);
    expect(component.isLoading()).toBe(false);
    vi.advanceTimersByTime(30_000);
    expect(getAttendanceReport).toHaveBeenCalledTimes(2);

    const refreshed = { ...report, totals: { ...totals, attended: 10 } };
    pending.next(refreshed);
    pending.complete();
    expect(component.report()).toBe(refreshed);
    expect(component.selectedReportEmployeeId()).toBe(2);
  });

  it('pauses when hidden, cancels stale requests on filter changes, and stops when closed', () => {
    const { fixture, component, getAttendanceReport } = openReport();
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
    vi.advanceTimersByTime(30_000);
    expect(getAttendanceReport).toHaveBeenCalledTimes(1);

    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
    const stale = new Subject<AttendanceReport>();
    getAttendanceReport.mockReturnValueOnce(stale);
    vi.advanceTimersByTime(30_000);

    component.selectedEmpNo = '2';
    const filtered = { ...report, employees: [report.employees[1]] };
    getAttendanceReport.mockReturnValue(of(filtered));
    component.runEnquiry();
    stale.next(report);
    expect(getAttendanceReport).toHaveBeenCalledTimes(3);
    expect(getAttendanceReport).toHaveBeenLastCalledWith('DETAIL', expect.objectContaining({ empNo: '2' }));
    expect(component.report()).toBe(filtered);

    fixture.destroy();
    vi.advanceTimersByTime(60_000);
    expect(getAttendanceReport).toHaveBeenCalledTimes(3);
  });
});
