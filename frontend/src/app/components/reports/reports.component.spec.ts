import { TestBed } from '@angular/core/testing';
import { of, Subject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AttendanceReport, Employee } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { ReportsComponent } from './reports.component';

describe('Attendance report filters', () => {
  it('clears only incompatible employee selections before querying', () => {
    TestBed.configureTestingModule({
      providers: [{ provide: ApiService, useValue: {} }, { provide: AuthService, useValue: {} }]
    });
    const page = TestBed.createComponent(ReportsComponent).componentInstance;
    page.employees.set([{ empNo: 'A', deptCode: 1, locCode: 2, jrsrInd: 'S' } as Employee]);
    const selections: string[] = [];
    page.runEnquiry = () => { selections.push(page.selectedEmpNo); };
    page.selectedEmpNo = 'A';
    page.selectedDeptCode = 1;
    page.onDeptChange();
    page.selectedLocCode = 3;
    page.onLocationChange();
    page.selectedLocCode = 2;
    page.selectedEmpNo = 'A';
    page.onStaffLevelChange('J');
    page.selectedJrsrInd = '';
    page.selectedEmpNo = 'A';
    page.selectedDeptCode = 4;
    page.onDeptChange();
    expect(selections).toEqual(['A', '', '', '']);
    expect(page.selectedLocCode).toBeNull();
  });

  it('exports the active tab by default and clears all-employees scope on every query', () => {
    const report = {
      type: 'DETAIL', from: '2026-12-01', to: '2026-12-03',
      employees: [100, 108].map(id => ({ employee: { id, number: String(id) } }))
    } as AttendanceReport;
    const requests: Array<{ ids: number[]; empNo?: string }> = [];
    const api = {
      getAttendanceReport: () => of(report),
      downloadAttendanceReport: (_type: string, filters: Record<string,string>, _format: string, ids: number[]) => {
        requests.push({ids, empNo: filters['empNo']});
        return of();
      }
    };
    TestBed.configureTestingModule({
      providers: [{ provide: ApiService, useValue: api }, { provide: AuthService, useValue: { isAdmin: () => true } }]
    });
    const page = TestBed.createComponent(ReportsComponent).componentInstance;
    page.runEnquiry();
    page.selectedReportEmployeeId.set(108);
    page.exportReport('pdf');
    page.isExporting.set(false);
    page.exportAll.set(true);
    page.exportReport('excel');
    expect(requests).toEqual([{ ids: [108], empNo: '108' }, { ids: [100, 108], empNo: undefined }]);
    page.runEnquiry();
    expect(page.exportAll()).toBe(false);
    expect(page.exportGroups().length).toBe(1);
  });
});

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
    expect(getAttendanceReport.mock.calls[1]).toEqual(['DETAIL', { ...getAttendanceReport.mock.calls[0][1], background: 'true' }]);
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
