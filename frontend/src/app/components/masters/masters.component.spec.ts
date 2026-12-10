import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { Employee } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { MastersComponent } from './masters.component';

describe('Employee Master access', () => {
  const employee: Employee = { empNo: '101', empName: 'Test Employee' };

  async function openEmployeeMaster(employeeMasterChanges: boolean) {
    const api = { saveEmployee: vi.fn(), deleteEmployee: vi.fn() };
    TestBed.configureTestingModule({
      imports: [MastersComponent],
      providers: [
        provideRouter([]),
        { provide: ApiService, useValue: api },
        { provide: AuthService, useValue: {
          getCapabilities: () => of({ accountChanges: false, employeeMasterChanges })
        } }
      ]
    });
    const fixture = TestBed.createComponent(MastersComponent);
    const master = fixture.componentInstance;
    vi.spyOn(master, 'loadAllMasters').mockImplementation(() => master.employees.set([employee]));
    fixture.detectChanges();
    await fixture.whenStable();
    const page: HTMLElement = fixture.nativeElement;
    return { api, fixture, master, page };
  }

  it('shows employee details without Add, Delete, or Save in shared mode', async () => {
    const { api, fixture, master, page } = await openEmployeeMaster(false);
    expect(page.querySelector('a[href="/AttendanceAdmin/login/login.jsf"]')).not.toBeNull();
    expect(page.querySelector('#btn-add-master')).toBeNull();
    expect(page.querySelector('.emp-master-table .btn-delete')).toBeNull();

    page.querySelector<HTMLButtonElement>('.emp-master-table tbody button')!.click();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(page.querySelector('fieldset.modal-emp-form[disabled]')).not.toBeNull();
    expect(page.querySelector('#btn-save-master')).toBeNull();

    master.saveMaster();
    await master.deleteItem('employees', employee);
    expect(api.saveEmployee).not.toHaveBeenCalled();
    expect(api.deleteEmployee).not.toHaveBeenCalled();
  });

  it('keeps the regular edit controls when employee master changes are permitted', async () => {
    const { fixture, page } = await openEmployeeMaster(true);
    expect(page.querySelector('#btn-add-master')).not.toBeNull();
    expect(page.querySelector('.emp-master-table .btn-delete')).not.toBeNull();

    page.querySelector<HTMLButtonElement>('.emp-master-table tbody button')!.click();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(page.querySelector('fieldset.modal-emp-form[disabled]')).toBeNull();
    expect(page.querySelector('#btn-save-master')).not.toBeNull();
  });
});
