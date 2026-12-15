import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { ErrorToastService } from '../../core/services/error-toast.service';
import { DialogService } from '../../core/services/dialog.service';
import { AccrualMonitorComponent } from './accrual-monitor.component';
import { csvCell, LeaveStatementComponent } from './leave-statement.component';
import { TeamCalendarComponent } from './team-calendar.component';

describe('Leave statements and monitoring', () => {
  it('escapes spreadsheet formulas and embedded quotes while retaining signed amounts', () => {
    expect(csvCell(' =1+1')).toBe('"\' =1+1"');
    expect(csvCell('a,"b"')).toBe('"a,""b"""');
    expect(csvCell(-2.5)).toBe('-2.5');
    expect(csvCell(null)).toBe('""');
  });

  function adminStatement(empNo: string) {
    const employees = new Subject<{ empNo: string; empName: string }[]>();
    const api = {
      getEmployees: () => employees.asObservable(),
      leaveStatement: vi.fn((year: number, number: string) => of({number, name: 'Employee', year, accounts: []}))
    };
    const auth = {isFullAdmin: () => true, currentUser: () => ({empNo})};
    TestBed.configureTestingModule({providers: [provideRouter([]), {provide: ApiService, useValue: api},
      {provide: AuthService, useValue: auth}]});
    const fixture = TestBed.createComponent(LeaveStatementComponent);
    fixture.componentInstance.year = 2026;
    fixture.detectChanges();
    return {employees, fixture, api, toast: TestBed.inject(ErrorToastService).toast};
  }

  it('waits for a selection when the admin login has no employee record', async () => {
    const {employees, fixture, api, toast} = adminStatement('999');
    expect(api.leaveStatement).not.toHaveBeenCalled();
    employees.next([{empNo:'108', empName:'Employee'}]);
    fixture.detectChanges();
    await fixture.whenStable();
    const root: HTMLElement = fixture.nativeElement;
    const select = root.querySelector('select')!;
    expect(select.selectedIndex).toBe(0);
    expect(select.disabled).toBe(false);
    expect(root.querySelector('button[type=submit]')?.hasAttribute('disabled')).toBe(true);
    expect(api.leaveStatement).not.toHaveBeenCalled();
    expect(toast()).toBeNull();
    select.value = '108';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(api.leaveStatement).toHaveBeenCalledExactlyOnceWith(2026,'108');
    expect(fixture.componentInstance.data()?.number).toBe('108');
    expect(toast()).toBeNull();
  });

  it('loads a linked admin’s own statement only after the directory confirms the employee', () => {
    const {employees, fixture, api} = adminStatement('108');
    expect(api.leaveStatement).not.toHaveBeenCalled();
    employees.next([{empNo:'100', empName:'Other'}, {empNo:'108', empName:'Administrator'}]);
    expect(api.leaveStatement).toHaveBeenCalledExactlyOnceWith(2026,'108');
    expect(fixture.componentInstance.busy()).toBe(false);
  });

  it('shows the directory error without requesting a statement if the employee list fails', () => {
    const {employees, fixture, api, toast} = adminStatement('108');
    employees.error(new Error('Unavailable'));
    expect(api.leaveStatement).not.toHaveBeenCalled();
    expect(fixture.componentInstance.busy()).toBe(false);
    expect(toast()?.message).toBe('Could not load employee details.');
  });

  it('loads only the signed-in employee and clears results on a year change', async () => {
    const api = {leaveStatement: vi.fn(() => of({number: '108', name: 'E', year: 2026, accounts: [
      {code:'ANNUAL', name:'Annual Leave', opening: 0, available:1.5, lines: []}
    ]}))};
    const auth = {isFullAdmin: () => false, currentUser: () => ({empNo: '108'})};
    TestBed.configureTestingModule({providers: [provideRouter([]), {provide: ApiService, useValue: api},
      {provide: AuthService, useValue: auth}]});
    const fixture = TestBed.createComponent(LeaveStatementComponent);
    fixture.componentInstance.year = 2026;
    fixture.detectChanges();
    await fixture.whenStable();
    expect(api.leaveStatement).toHaveBeenCalledExactlyOnceWith(2026, '108');
    const root: HTMLElement = fixture.nativeElement;
    expect(root.querySelector('select')).toBeNull();
    expect(root.querySelector('.highlight')?.textContent).toContain('1.50');
    const input = root.querySelector('input')!;
    input.value = '2025';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(fixture.componentInstance.account()).toBeUndefined();
    expect(root.querySelector('button.btn-primary')?.hasAttribute('disabled')).toBe(true);
  });

  it('shows approved absences without admin controls in the personal calendar', () => {
    const api = {teamCalendar: vi.fn(() => of({name: 'Team', minimum: 2, days: [
      {date: '2026-12-03', working: true, available: 1, teamSize: 2, belowMinimum: true, away: [{name: 'Testing', period: 'PM'}]}
    ]}))};
    TestBed.configureTestingModule({providers: [{provide: ApiService, useValue: api},
      {provide: AuthService, useValue: {isFullAdmin: () => false}}]});
    const fixture = TestBed.createComponent(TeamCalendarComponent);
    fixture.componentInstance.month = '2026-12';
    fixture.detectChanges();
    const root: HTMLElement = fixture.nativeElement;
    expect(api.teamCalendar).toHaveBeenCalledExactlyOnceWith('2026-12', undefined);
    expect(root.querySelector('input[name=minimum]')).toBeNull();
    expect(root.querySelector('.month button.warn')).toBeTruthy();
    expect(root.querySelector('aside')?.textContent).toContain('Testing');
  });

  it('requires confirmation for the entire preview and reloads on a stale posting', async () => {
    const batch = {month:'2024-01', outstanding:2, credit:5, ignored:0, token:'original', months: [], runs: [],
      people:[{id:1, name:'First', number:'A', eligible:true}, {id:2, name:'Second', number:'B', eligible:true}]};
    const api = {accrualPreview: vi.fn(() => of(batch)), postAccrual: vi.fn(() => throwError(() => ({status:409})))};
    TestBed.configureTestingModule({providers: [provideRouter([]), {provide:ApiService, useValue:api}]});
    const fixture = TestBed.createComponent(AccrualMonitorComponent);
    const page = fixture.componentInstance, dialog = TestBed.inject(DialogService);
    page.month = batch.month;
    fixture.detectChanges();
    page.search.set('First');
    expect(page.people()).toHaveLength(1);
    const cancelled = page.post();
    expect(dialog.activeDialog()?.message).toContain('2 employees');
    dialog.cancel();
    await cancelled;
    expect(api.postAccrual).not.toHaveBeenCalled();
    const confirmed = page.post();
    dialog.accept();
    await confirmed;
    expect(api.postAccrual).toHaveBeenCalledExactlyOnceWith(batch.month, 'original');
    expect(api.accrualPreview).toHaveBeenCalledTimes(2);
    expect(page.busy()).toBe(false);
  });
});
