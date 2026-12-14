import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DashboardComponent } from './dashboard.component';

describe('Dashboard attendance progress', () => {
  it('renders percentages and leave counts from the department counts', async () => {
    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { isFullAdmin: () => false, isAdmin: () => false } },
        { provide: ApiService, useValue: {
          getLiveDeptStatus: () => of([
            { deptCode: 10, deptName: 'One', totalEmployees: 15, presentCount: 0, onLeaveCount: 0, absentCount: 15 },
            { deptCode: 20, deptName: 'Two', totalEmployees: 4, presentCount: 3, onLeaveCount: 1, absentCount: 0 },
            { deptCode: 30, deptName: 'Three', totalEmployees: 0, presentCount: 0, onLeaveCount: 0, absentCount: 0 },
          ]),
        } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const report: HTMLElement = fixture.nativeElement;
    const bars = Array.from(report.querySelectorAll('[role="progressbar"]'));

    expect(bars.map(bar => bar.getAttribute('aria-valuenow'))).toEqual(['0', '75', '0']);
    expect(Array.from(report.querySelectorAll<HTMLElement>('.progress-bar-fill'), bar => bar.style.width))
      .toEqual(['0%', '75%', '0%']);
    expect(Array.from(report.querySelectorAll('.progress-text'), cell => cell.textContent?.trim()))
      .toEqual(['0%', '75%', '0%']);
    expect(fixture.componentInstance.totalLeave()).toBe(1);
  });
});
