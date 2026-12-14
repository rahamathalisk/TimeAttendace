import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { YearEndRow } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import { AttendanceExceptionsComponent } from './attendance-exceptions.component';
import { YearEndLeaveComponent } from './year-end-leave.component';

describe('Review screens', () => {
  it('counts each date once and links directly to its report and pending corrections', () => {
    const items = [
      {number: '108', name: 'Employee A', date: '2026-12-08', issues: ['Shortage', 'Pending correction'],
        attended: 60, shortage: 30, requests: [17, 18]},
      {number: '109', name: 'Employee B', date: '2026-12-08', issues: ['Shortage'], requests: [], attended: 7, shortage: 35}
    ];
    TestBed.configureTestingModule({providers: [
      provideRouter([]), {provide: ApiService, useValue: {getAttendanceExceptions: () => of(items)}}
    ]});
    const fixture = TestBed.createComponent(AttendanceExceptionsComponent);
    const page = fixture.componentInstance;
    fixture.detectChanges();
    expect(page.matches().length).toBe(2);
    page.query.set('#108');
    page.issue.set('Pending correction');
    fixture.detectChanges();
    const root: HTMLElement = fixture.nativeElement;
    expect(root.querySelectorAll('tbody tr').length).toBe(1);
    expect(root.querySelectorAll('td a[href*="punch-corrections"]').length).toBe(2);
    expect(root.querySelector('td a')?.getAttribute('href')).toBe('/reports?empNo=108&day=2026-12-08');
    expect(page.counts().find(tag => tag.issue === 'Shortage')?.count).toBe(1);
  });

  it('protects manual balances and requires confirmation before applying one reviewed difference', async () => {
    const row: YearEndRow = {year: 2024, employeeId: 1, number: '108', name: 'Employee A',
      sourceId: 2, targetId: 3, sourceVersion: 5, targetVersion: 7, opening: 4, closing: 10, difference: 6,
      automatic: true, pending: 0, heldFridays: 0, returnsDue: 0, state: 'Ready to review'};
    const api = {getYearEndReview: vi.fn(() => of([row])), approveYearEnd: vi.fn(() => of(null))};
    TestBed.configureTestingModule({providers: [{provide: ApiService, useValue: api}]});
    const fixture = TestBed.createComponent(YearEndLeaveComponent);
    const page = fixture.componentInstance;
    const dialog = TestBed.inject(DialogService);
    page.year = row.year;
    fixture.detectChanges();
    await page.approve({...row, automatic: false});
    expect(dialog.activeDialog()).toBeNull();
    const cancelled = page.approve(row);
    dialog.cancel();
    await cancelled;
    expect(api.approveYearEnd).not.toHaveBeenCalled();
    const approved = page.approve(row);
    expect(dialog.activeDialog()?.comment?.required).toBe(true);
    dialog.activeDialog()?.comment?.value.set('Checked annual balance');
    dialog.accept();
    await approved;
    expect(api.approveYearEnd).toHaveBeenCalledExactlyOnceWith(row, 'Checked annual balance');
    expect(api.getYearEndReview).toHaveBeenCalledTimes(2);
  });
});
