import { TestBed } from '@angular/core/testing';
import { Employee } from '../../core/models/models';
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
});
