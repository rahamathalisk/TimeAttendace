import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { Employee } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DialogService } from '../../core/services/dialog.service';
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

  it('shows active employees first and filters the same statuses displayed in the table', async () => {
    const { fixture, master, page } = await openEmployeeMaster(true);
    master.employees.set([
      { empNo: '103', empName: 'Inactive Employee', status: 'D' },
      { empNo: '102', empName: 'Active Employee', status: 'A' },
      { empNo: '104', empName: 'Blocked Employee', status: 'B' },
      { empNo: '101', empName: 'Another Active Employee', status: 'A' }
    ]);
    fixture.detectChanges();
    await fixture.whenStable();

    const status = page.querySelector<HTMLSelectElement>('#employee-status-filter')!;
    const employeeNumbers = () => Array.from(
      page.querySelectorAll('.emp-master-table tbody code'), cell => cell.textContent?.trim()
    );
    expect(status.value).toBe('ALL');
    expect(employeeNumbers()).toEqual(['102', '101', '103', '104']);

    status.value = 'D';
    status.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(employeeNumbers()).toEqual(['103', '104']);

    status.value = 'A';
    status.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(employeeNumbers()).toEqual(['102', '101']);

    page.querySelector<HTMLButtonElement>('.emp-filters-grid .filter-actions button')!.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(status.value).toBe('ALL');
    expect(employeeNumbers()).toEqual(['102', '101', '103', '104']);
  });
});

it('opens Locations for a GPS Pins bookmark and saves the radius through Location Master', async () => {
  const sharq = { locCode: 1, locDesc: 'Sharq', latitude: '29.386153', longitude: '47.983689', radius: 1500 };
  const saveLocation = vi.fn().mockReturnValue(of(sharq));
  TestBed.configureTestingModule({
    imports: [MastersComponent],
    providers: [
      provideRouter([]),
      { provide: ActivatedRoute, useValue: { queryParams: of({ tab: 'pins' }) } },
      { provide: ApiService, useValue: { saveLocation, getLocations: () => of([sharq]) } },
      { provide: AuthService, useValue: {
        getCapabilities: () => of({ accountChanges: false, employeeMasterChanges: true })
      } }
    ]
  });
  const fixture = TestBed.createComponent(MastersComponent);
  const master = fixture.componentInstance;
  vi.spyOn(master, 'loadAllMasters').mockImplementation(() => master.locations.set([
    sharq,
    { locCode: 2, locDesc: 'Missing coordinates' },
    { locCode: 3, locDesc: 'Invalid coordinates', latitude: '91', longitude: '47' }
  ]));
  fixture.detectChanges();
  await fixture.whenStable();

  expect(master.activeTab()).toBe('locations');
  const page: HTMLElement = fixture.nativeElement;
  expect(page.querySelector('tbody')?.textContent).toContain('1500 m');
  const mapLinks = page.querySelectorAll<HTMLAnchorElement>('tbody a.location-map-link');
  expect(mapLinks).toHaveLength(1);
  expect(mapLinks[0].href).toBe('https://www.google.com/maps/search/?api=1&query=29.386153%2C47.983689');
  expect(mapLinks[0].target).toBe('_blank');
  page.querySelector<HTMLButtonElement>('tbody .btn-edit')!.click();
  fixture.detectChanges();
  master.newLoc.radius = 1200;
  page.querySelector<HTMLButtonElement>('#btn-save-master')!.click();
  expect(saveLocation).not.toHaveBeenCalled();
  TestBed.inject(DialogService).accept();
  await fixture.whenStable();
  expect(saveLocation).toHaveBeenCalledWith(expect.objectContaining({ locCode: 1, radius: 1200 }));
});
