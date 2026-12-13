import { createErrorToast } from '../../core/services/error-toast.service';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { anyToIso, toLocalIso } from '../../core/date/date-format';
import { ChangeDetectorRef, Component, DestroyRef, OnInit, signal, computed, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { ApiService } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import {
  Company,
  Department,
  Location,
  DeptLocation,
  Parameter,
  Shift,
  Employee,
  Designation,
  NationalityItem,
  OfficeLocPin
} from '../../core/models/models';

type MasterTab = 'employees' | 'departments' | 'companies' | 'locations' | 'dept-locations' | 'shifts' | 'parameters' | 'parameter-types' | 'pins';

interface ParameterCategory {
  code: string;
  name: string;
  entryCount: number;
  status: string;
}

const TYPE_HEADER_CODE = '999';

@Component({
  selector: 'app-masters',
  standalone: true,
  imports: [TranslatePipe, CommonModule, FormsModule, RouterLink, DdMmYyyyDateInputDirective],
  templateUrl: './masters.component.html',
  styleUrls: ['./masters.component.scss']
})
export class MastersComponent implements OnInit {
  private readonly language = inject(LanguageService);
  private readonly authService = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  readonly employeeDeletionDeactivates = signal(false);
  readonly employeeMasterChanges = signal<boolean | null>(null);
  readonly maxEmployeePhotoBytes = 65_535;
  activeTab = signal<MasterTab>('employees');
  isLoading = signal<boolean>(false);
  filterSearch = signal<string>('');
  paramCategory = signal('');

  // Employee Roster Filter Panel State (From JSF Employee Master)
  empFilterDept = signal<number | null>(null);
  empFilterLoc = signal<number | null>(null);
  empFilterStatus = signal<'ALL' | 'A' | 'D'>('ALL');
  empFilterJrsr = signal<string>('ALL');

  // Master Data
  employees = signal<Employee[]>([]);
  departments = signal<Department[]>([]);
  companies = signal<Company[]>([]);
  locations = signal<Location[]>([]);
  deptLocations = signal<DeptLocation[]>([]);
  shifts = signal<Shift[]>([]);
  parameters = signal<Parameter[]>([]);
  pins = signal<OfficeLocPin[]>([]);
  designations = signal<Designation[]>([]);
  nationalities = signal<NationalityItem[]>([]);
  // Shift groups from parameters (where recdId === 'SGRP' && parmCd !== '999')
  shiftGroups = computed(() => {
    return this.parameters().filter(p => (p.recdId === 'SGRP' || p.paraType === 'SGRP') && p.parmCd !== '999');
  });

  readonly parameterEntries = computed(() => this.parameters().filter(p => !this.isTypeHeader(p)));
  readonly paramCategories = computed(() => {
    const categories = new Map<string, ParameterCategory>();
    for (const parameter of this.parameters()) {
      if ((parameter.cntryCd ?? 1) !== 1) continue;
      const code = parameter.recdId || parameter.paraType;
      if (!code) continue;
      const category = categories.get(code) ?? { code, name: '', entryCount: 0, status: 'A' };
      if (this.isTypeHeader(parameter)) {
        category.name = parameter.lngDesc || parameter.paraDesc || '';
        category.status = parameter.status ?? '';
      } else {
        category.entryCount++;
      }
      categories.set(code, category);
    }
    return Array.from(categories.values()).sort((a, b) => a.code.localeCompare(b.code));
  });
  readonly activeParameterCategories = computed(() => this.paramCategories().filter(category => category.status === 'A'));
  readonly filteredParameterCategories = computed(() => {
    const search = this.filterSearch().trim().toLowerCase();
    return this.paramCategories().filter(category => category.code.toLowerCase().includes(search)
      || category.name.toLowerCase().includes(search));
  });

  private isTypeHeader(parameter: Parameter): boolean {
    return (parameter.parmCd || parameter.paraCode) === TYPE_HEADER_CODE;
  }

  // Modal / Form state
  showModal = signal<boolean>(false);
  isEditMode = signal<boolean>(false);
  modalTitle = signal<string>('');
  private readonly saveError = createErrorToast();
  saveSuccess = signal<string>('');
  savingParameterType = signal(false);
  parameterTypeForm = { code: '', name: '' };

  // Form Models - Comprehensive Employee Master matching JSF
  newEmp: Partial<Employee> = {
    empNo: '',
    empName: '',
    arEmpName: '',
    gender: 'M',
    desigCode: '',
    nationality: '1',
    compCode: 1,
    deptCode: 1,
    locCode: 1,
    doj: '',
    dob: '',
    email: '',
    mobile: undefined,
    jrsrInd: 'J',
    shiftGrp: 1,
    photo: '',
    status: 'A',
    terminateDate: '',
    cntryCd: 1
  };

  newDept: Partial<Department> = { deptName: '', deptNameAr: '', cntryCd: 1, status: 'A' };
  newCompany: Partial<Company> = { compName: '', cntryCd: 1, status: 'A' };
  newLoc: Partial<Location> = { locName: '', locDesc: '', latitude: '29.386153', longitude: '47.983688', radius: 1000, cntryCd: 1, status: 'A' };
  newDeptLoc: Partial<DeptLocation> = { deptCode: 1, locCode: 1, cntryCd: 1, status: 'A' };
  deptLocFilterDept = signal<number | null>(null);
  newShift: Partial<Shift> = { empNo: '', deptCode: 1, location: 1, shiftGrp: 1, inTime: '07:30', outTime: '16:30', shift2InTime: '', shift2OutTime: '', graceInTime: 60, graceOutTime: 60, status: 'A' };
  newParam: Partial<Parameter> = { recdId: 'DESG', parmCd: '', lngDesc: '', shtDesc: '', string1: '', string2: '', number1: undefined, number2: undefined, date1Str: '', date2Str: '', date3Str: '', date4Str: '', status: 'A' };
  newPin: Partial<OfficeLocPin> = { deptNo: 1, location: 1, gate: 1, latitude: '29.386153', longitude: '47.983688', radius: '500', status: 'A' };

  constructor(
    private apiService: ApiService,
    private route: ActivatedRoute,
    private dialogService: DialogService,
    private changeDetector: ChangeDetectorRef
  ) { }

  ngOnInit(): void {
    this.authService.getCapabilities().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: capabilities => {
        this.employeeMasterChanges.set(capabilities.employeeMasterChanges === true);
        this.employeeDeletionDeactivates.set(capabilities.employeeDeletionDeactivates === true);
      },
      error: () => this.employeeMasterChanges.set(false)
    });
    this.route.queryParams.subscribe(params => {
      const tab = params['tab'] as MasterTab | undefined;
      if (tab && ['employees', 'departments', 'companies', 'locations', 'dept-locations', 'shifts', 'parameters', 'parameter-types', 'pins'].includes(tab)) {
        this.setTab(tab);
      }
      if (tab === 'parameters' && typeof params['category'] === 'string') this.paramCategory.set(params['category']);
    });
    this.loadAllMasters();
  }

  setTab(tab: MasterTab): void {
    this.activeTab.set(tab);
    this.filterSearch.set('');
    this.saveError.clear();
    this.saveSuccess.set('');
  }

  loadAllMasters(): void {
    this.isLoading.set(true);

    this.apiService.getEmployees().subscribe({
      next: data => this.employees.set(data),
      error: err => console.error('Error fetching employees:', err)
    });

    this.apiService.getDepartments().subscribe({
      next: data => this.departments.set(data),
      error: err => console.error('Error fetching departments:', err)
    });

    this.apiService.getCompanies().subscribe({
      next: data => this.companies.set(data),
      error: err => console.error('Error fetching companies:', err)
    });

    this.apiService.getLocations().subscribe({
      next: data => this.locations.set(data),
      error: err => console.error('Error fetching locations:', err)
    });

    this.apiService.getDeptLocations(undefined, undefined, true).subscribe({
      next: data => this.deptLocations.set(data),
      error: err => console.error('Error fetching dept-locations:', err)
    });

    this.apiService.getShifts().subscribe({
      next: data => this.shifts.set(data),
      error: err => console.error('Error fetching shifts:', err)
    });

    this.apiService.getParameters(undefined, true).subscribe({
      next: data => this.parameters.set(data),
      error: err => console.error('Error fetching parameters:', err)
    });

    this.apiService.getDesignations().subscribe({
      next: data => this.designations.set(data),
      error: err => console.error('Error fetching designations:', err)
    });

    this.apiService.getNationalities().subscribe({
      next: data => this.nationalities.set(data),
      error: err => console.error('Error fetching nationalities:', err)
    });

    this.apiService.getOfficeLocPins().subscribe({
      next: data => {
        this.pins.set(data);
        this.isLoading.set(false);
      },
      error: err => {
        console.error('Error fetching pins:', err);
        this.isLoading.set(false);
      }
    });
  }

  // Lookup Helpers for Resolving Codes to Human Readable Descriptions
  getDesigName(code?: string): string {
    if (!code) return '-';
    const found = this.designations().find(d => d.desgCode === String(code));
    return found ? found.desgDesc : `Desig #${code}`;
  }

  getNationalityName(code?: string): string {
    if (!code) return '-';
    const found = this.nationalities().find(n => n.natCode === String(code));
    return found ? found.natDesc : `Nat #${code}`;
  }

  getDeptName(code?: number): string {
    if (!code) return '-';
    const found = this.departments().find(d => d.deptCode === code);
    return found ? found.deptName : `Dept #${code}`;
  }

  getLocName(code?: number): string {
    if (!code) return '-';
    const found = this.locations().find(l => l.locCode === code);
    return found ? (found.locDesc || found.locName || `Loc #${code}`) : `Loc #${code}`;
  }

  getCompName(code?: number): string {
    if (!code) return '-';
    const found = this.companies().find(c => (c.compCd === code || c.compCode === code));
    return found ? (found.compName || found.companyName || `Comp #${code}`) : `Comp #${code}`;
  }

  // Get locations filtered by department (using deptLocations or fallback to all locations)
  getDeptLocationsFor(deptCode?: number): Location[] {
    if (!deptCode) return this.locations();
    const linkedLocCodes = this.deptLocations()
      .filter(dl => dl.deptCode === deptCode && dl.status === 'A')
      .map(dl => dl.locCode);

    if (linkedLocCodes.length > 0) {
      return this.locations().filter(l => linkedLocCodes.includes(l.locCode));
    }
    return this.locations();
  }

  onDeptChangedInModal(): void {
    const locs = this.getDeptLocationsFor(this.newEmp.deptCode);
    if (locs.length > 0) {
      this.newEmp.locCode = locs[0].locCode;
    }
  }

  // Photo handling
  onPhotoSelected(input: HTMLInputElement): void {
    const file = input.files?.[0];
    if (!file) return;
    if (file.size > this.maxEmployeePhotoBytes) {
      this.saveError.show('Photo size must not exceed 65,535 bytes.');
      input.value = '';
      return;
    }
    const employee = this.newEmp;
    const reader = new FileReader();
    reader.onload = () => {
      if (!this.showModal() || this.newEmp !== employee || input.files?.[0] !== file) return;
      employee.photo = String(reader.result);
      this.saveError.clear();
      this.changeDetector.markForCheck();
    };
    reader.readAsDataURL(file);
  }

  removePhoto(input: HTMLInputElement): void {
    input.value = '';
    this.newEmp.photo = '';
    this.newEmp.photoBase64 = '';
  }

  onShiftEmpChanged(): void {
    const emp = this.employees().find(e => e.empNo === this.newShift.empNo);
    if (emp) {
      this.newShift.deptCode = emp.deptCode || 1;
      this.newShift.location = emp.locCode || 1;
    }
  }

  onShiftGroupChanged(): void {
    const grp = this.shiftGroups().find(g => String(g.parmCd) === String(this.newShift.shiftGrp));
    if (grp) {
      if (grp.date1Str) this.newShift.inTime = grp.date1Str;
      if (grp.date2Str) this.newShift.outTime = grp.date2Str;
      this.newShift.shift2InTime = grp.date3Str || '';
      this.newShift.shift2OutTime = grp.date4Str || '';
    }
  }

  openAddModal(): void {
    if (this.activeTab() === 'employees' && !this.employeeMasterChanges()) return;
    this.isEditMode.set(false);
    this.saveError.clear();
    this.saveSuccess.set('');
    const tab = this.activeTab();

    if (tab === 'employees') {
      this.modalTitle.set('Add New Employee');
      const defaultDept = this.departments()[0]?.deptCode || 1;
      const defaultLocs = this.getDeptLocationsFor(defaultDept);
      this.newEmp = {
        empNo: '',
        empName: '',
        arEmpName: '',
        gender: 'M',
        desigCode: this.designations()[0]?.desgCode || '1',
        nationality: this.nationalities()[0]?.natCode || '1',
        compCode: this.companies()[0]?.compCd || 1,
        deptCode: defaultDept,
        locCode: defaultLocs[0]?.locCode || 1,
        doj: toLocalIso(new Date()),
        dob: '',
        email: '',
        mobile: undefined,
        jrsrInd: 'J',
        shiftGrp: 1,
        photo: '',
        photoBase64: '',
        status: 'A',
        terminateDate: '',
        cntryCd: 1
      };
    } else if (tab === 'departments') {
      this.modalTitle.set('Add New Department');
      this.newDept = { deptName: '', deptNameAr: '', cntryCd: 1, status: 'A' };
    } else if (tab === 'companies') {
      this.modalTitle.set('Add New Company');
      this.newCompany = { compName: '', cntryCd: 1, status: 'A' };
    } else if (tab === 'locations') {
      this.modalTitle.set('Add New Location');
      this.newLoc = { locName: '', locDesc: '', latitude: '29.386153', longitude: '47.983688', radius: 1000, cntryCd: 1, status: 'A' };
    } else if (tab === 'dept-locations') {
      this.modalTitle.set('Map Department to Location');
      this.newDeptLoc = {
        deptCode: this.departments()[0]?.deptCode || 1,
        locCode: this.locations()[0]?.locCode || 1,
        cntryCd: 1,
        status: 'A'
      };
    } else if (tab === 'shifts') {
      this.modalTitle.set('Assign Employee Shift');
      const firstEmp = this.employees()[0];
      const defaultGrp = this.shiftGroups()[0];
      this.newShift = {
        empNo: firstEmp?.empNo || '101',
        deptCode: firstEmp?.deptCode || this.departments()[0]?.deptCode || 1,
        location: firstEmp?.locCode || this.locations()[0]?.locCode || 1,
        shiftGrp: defaultGrp ? +(defaultGrp.parmCd || '1') : 1,
        inTime: defaultGrp?.date1Str || '07:30',
        outTime: defaultGrp?.date2Str || '16:30',
        shift2InTime: defaultGrp?.date3Str || '',
        shift2OutTime: defaultGrp?.date4Str || '',
        graceInTime: 60,
        graceOutTime: 60,
        status: 'A'
      };
    } else if (tab === 'parameters') {
      this.modalTitle.set('Add Parameter Record');
      const selected = this.paramCategory() || 'DESG';
      const curCat = this.activeParameterCategories().some(category => category.code === selected) ? selected : '';
      this.newParam = { recdId: curCat, parmCd: '', lngDesc: '', shtDesc: '', string1: '', string2: '', number1: undefined, number2: undefined, date1Str: '', date2Str: '', date3Str: '', date4Str: '', status: 'A' };
    } else if (tab === 'parameter-types') {
      this.modalTitle.set('Add Parameter Type');
      this.parameterTypeForm = { code: '', name: '' };
    } else if (tab === 'pins') {
      this.modalTitle.set('Add GPS Geo-Fence Pin');
      this.newPin = {
        deptNo: this.departments()[0]?.deptCode || 1,
        location: this.locations()[0]?.locCode || 1,
        gate: 1,
        latitude: '29.386153',
        longitude: '47.983688',
        radius: '500',
        status: 'A'
      };
    }
    this.showModal.set(true);
  }

  /** API date (ISO string, timestamp, or DD/MM/YYYY) -> 'yyyy-MM-dd' for the form.
   * Previously used toISOString(), which converts to UTC: in Kuwait (UTC+3) a
   * date at local midnight came back as the previous day, so every edit+save
   * silently moved the employee's dates one day earlier. */
  private formatDateForInput(dateVal: any): string {
    return anyToIso(dateVal);
  }

  openEditModal(item: any): void {
    this.isEditMode.set(true);
    this.saveError.clear();
    this.saveSuccess.set('');
    const tab = this.activeTab();

    if (tab === 'employees') {
      const title = this.employeeMasterChanges() ? "Edit Employee {0}" : "View Employee {0}";
      this.modalTitle.set(this.language.message(title, item.empNo));
      this.newEmp = {
        ...item,
        compCode: item.compCode ?? item.compCd ?? 1,
        doj: this.formatDateForInput(item.doj || item.joiningDate),
        dob: this.formatDateForInput(item.dob),
        terminateDate: this.formatDateForInput(item.terminateDate),
        mobile: item.mobile ?? (item.mobileNo ? parseInt(item.mobileNo, 10) : undefined),
        email: item.email ?? item.emailId,
        shiftGrp: item.shiftGrp ?? item.shiftGrpCd,
        photo: item.photoBase64 || item.photo || '',
        status: item.status || 'A'
      };
    } else if (tab === 'companies') {
      this.modalTitle.set(this.language.message("Edit Company #{0}", item.compCd));
      this.newCompany = { ...item, compName: item.compName || item.companyName, cntryCd: 1 };
    } else if (tab === 'locations') {
      this.modalTitle.set(this.language.message("Edit Location #{0}", item.locCode));
      this.newLoc = { ...item, locName: item.locName || item.locDesc, locDesc: item.locDesc || item.locName };
    } else if (tab === 'dept-locations') {
      this.modalTitle.set(this.language.message("Edit Department Location #{0}", item.id));
      this.newDeptLoc = { ...item };
    } else if (tab === 'shifts') {
      this.modalTitle.set(this.language.message("Edit Shift for {0}", item.empName || item.empNo));
      this.newShift = {
        ...item,
        inTime: item.shift1FromStr || item.inTime || '07:30',
        outTime: item.shift1ToStr || item.outTime || '16:30',
        shift2InTime: item.shift2FromStr || item.shift2InTime || '',
        shift2OutTime: item.shift2ToStr || item.shift2OutTime || '',
        graceInTime: item.graceInTime ?? 60,
        graceOutTime: item.graceOutTime ?? 60
      };
    } else if (tab === 'parameters') {
      this.modalTitle.set(this.language.message("Edit Parameter [{0} / {1}]", item.recdId || item.paraType, item.parmCd || item.paraCode));
      this.newParam = {
        ...item,
        recdId: item.recdId || item.paraType,
        parmCd: item.parmCd || item.paraCode,
        lngDesc: item.lngDesc || item.paraDesc,
        shtDesc: item.shtDesc || item.paraDescAr,
        date1Str: item.date1Str || '',
        date2Str: item.date2Str || '',
        date3Str: item.date3Str || '',
        date4Str: item.date4Str || ''
      };
    } else if (tab === 'pins') {
      this.modalTitle.set(this.language.message("Edit GPS Pin #{0}", item.id || item.pinId));
      this.newPin = { ...item, id: item.id || item.pinId, deptNo: item.deptNo || item.deptCode, location: item.location || item.locCode };
    } else if (tab === 'departments') {
      this.modalTitle.set(this.language.message("Edit Department #{0}", item.deptCode));
      this.newDept = { ...item };
    }
    this.showModal.set(true);
  }

  editParameterType(category: ParameterCategory): void {
    this.isEditMode.set(true);
    this.saveError.clear();
    this.modalTitle.set('Edit Parameter Type');
    this.parameterTypeForm = { code: category.code, name: category.name };
    this.showModal.set(true);
  }

  closeModal(): void {
    if (this.savingParameterType()) return;
    this.showModal.set(false);
    this.saveError.clear();
  }

  saveMaster(): void {
    const tab = this.activeTab();
    this.saveError.clear();

    if (tab === 'employees') {
      if (!this.employeeMasterChanges()) return;
      // The list API can return empNo as a number; calling .trim() on that threw a
      // TypeError, which silently aborted Save with no message at all.
      this.newEmp.empNo = String(this.newEmp.empNo ?? '');
      this.newEmp.empName = String(this.newEmp.empName ?? '');
      if (!this.newEmp.empNo || !this.newEmp.empNo.trim()) {
        this.saveError.show('Employee Number is required.');
        return;
      }
      if (!this.newEmp.empName || !this.newEmp.empName.trim()) {
        this.saveError.show('Employee Name is required.');
        return;
      }
      const isUpdate = this.isEditMode();
      // Legacy records can have missing values that are required for new employees.
      if (!isUpdate) {
        const requiredFields: [unknown, string][] = [
          [this.newEmp.deptCode, 'Please select a Department.'],
          [this.newEmp.locCode, 'Please select a Location.'],
          [this.newEmp.desigCode, 'Please select a Designation.'],
          [this.newEmp.nationality, 'Please select a Nationality.'],
          [this.newEmp.doj, 'Please enter Joining Date.']
        ];
        const missingField = requiredFields.find(([value]) => !value);
        if (missingField) {
          this.saveError.show(missingField[1]);
          return;
        }
      }

      const photoVal = this.newEmp.photo || this.newEmp.photoBase64;
      const payload: Partial<Employee> = {
        ...this.newEmp,
        empNo: this.newEmp.empNo.trim(),
        empName: this.newEmp.empName.trim(),
        compCode: this.newEmp.compCode ?? 1,
        shiftGrp: this.newEmp.shiftGrp == null ? undefined : Number(this.newEmp.shiftGrp),
        shiftGrpCd: undefined,
        photo: undefined,
        photoBase64: photoVal ?? undefined,
        cntryCd: this.newEmp.cntryCd ?? 1
      };

      this.apiService.saveEmployee(payload).subscribe({
        next: (saved) => {
          this.closeModal();
          if (isUpdate) {
            this.saveSuccess.set(this.language.message("Employee {0} updated.", saved.empNo));
          }
          this.apiService.getEmployees().subscribe(d => this.employees.set(d));
          this.apiService.getShifts().subscribe(d => this.shifts.set(d));
        },
        error: err => this.saveError.show('Failed to save employee: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'departments') {
      if (!this.newDept.deptName) {
        this.saveError.show('Department Name is required.');
        return;
      }
      this.apiService.saveDepartment(this.newDept).subscribe({
        next: () => {
          this.closeModal();
          this.apiService.getDepartments().subscribe(d => this.departments.set(d));
        },
        error: err => this.saveError.show('Failed to save department: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'companies') {
      if (!this.newCompany.compName && !this.newCompany.companyName) {
        this.saveError.show('Company Name is required.');
        return;
      }
      const compPayload: Partial<Company> = {
        ...this.newCompany,
        compName: this.newCompany.compName || this.newCompany.companyName,
        companyName: this.newCompany.compName || this.newCompany.companyName,
        cntryCd: 1
      };
      this.apiService.saveCompany(compPayload).subscribe({
        next: () => {
          this.closeModal();
          this.apiService.getCompanies().subscribe(d => this.companies.set(d));
        },
        error: err => this.saveError.show('Failed to save company: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'locations') {
      if (!this.newLoc.locName && !this.newLoc.locDesc) {
        this.saveError.show('Location Name is required.');
        return;
      }
      const locPayload: Partial<Location> = {
        ...this.newLoc,
        locDesc: this.newLoc.locName || this.newLoc.locDesc,
        locName: this.newLoc.locName || this.newLoc.locDesc
      };
      this.apiService.saveLocation(locPayload).subscribe({
        next: () => {
          this.closeModal();
          this.apiService.getLocations().subscribe(d => this.locations.set(d));
        },
        error: err => this.saveError.show('Failed to save location: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'dept-locations') {
      if (!this.newDeptLoc.deptCode || !this.newDeptLoc.locCode) {
        this.saveError.show('Please select both Department and Location.');
        return;
      }
      this.apiService.saveDeptLocation(this.newDeptLoc).subscribe({
        next: () => {
          this.closeModal();
          this.apiService.getDeptLocations(undefined, undefined, true).subscribe(d => this.deptLocations.set(d));
        },
        error: err => this.saveError.show('Failed to save Department Location: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'shifts') {
      if (!this.newShift.empNo) {
        this.saveError.show('Please select an employee.');
        return;
      }
      const selectedEmp = this.employees().find(e => String(e.empNo) === String(this.newShift.empNo));
      const secondIn = this.newShift.shift2InTime || '';
      const secondOut = this.newShift.shift2OutTime || '';
      if (Boolean(secondIn) !== Boolean(secondOut)) {
        this.saveError.show('Enter both times for the second shift or leave both empty.');
        return;
      }
      const shiftPayload = {
        ...this.newShift,
        deptCode: selectedEmp?.deptCode || this.newShift.deptCode || 1,
        location: selectedEmp?.locCode || this.newShift.location || 1,
        shift1FromStr: this.newShift.inTime || '07:30',
        shift1ToStr: this.newShift.outTime || '16:30',
        shift2FromStr: secondIn,
        shift2ToStr: secondOut,
        shift2InTime: secondIn,
        shift2OutTime: secondOut,
        gracePeriod: this.newShift.graceInTime
      };
      this.apiService.saveShift(shiftPayload).subscribe({
        next: () => {
          this.closeModal();
          this.apiService.getShifts().subscribe(d => this.shifts.set(d));
        },
        error: err => this.saveError.show('Failed to save shift: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'parameter-types') {
      this.saveParameterType();
    } else if (tab === 'parameters') {
      const recdId = (this.newParam.recdId || this.newParam.paraType || '').trim();
      const parmCd = (this.newParam.parmCd || this.newParam.paraCode || '').trim();
      const desc = (this.newParam.lngDesc || this.newParam.paraDesc || '').trim();
      if (!recdId || !parmCd || !desc) {
        this.saveError.show('Record Type, Param Code, and Description are required.');
        return;
      }
      if (recdId.length > 4) {
        this.saveError.show('Record Type must not exceed 4 characters.');
        return;
      }
      if (parmCd.length > 3) {
        this.saveError.show('Param Code must not exceed 3 characters.');
        return;
      }
      if (parmCd === TYPE_HEADER_CODE) {
        this.saveError.show('Code 999 is reserved for the parameter type name.');
        return;
      }
      if (!this.isEditMode() && !this.activeParameterCategories().some(category => category.code === recdId)) {
        this.saveError.show('Select an active record type.');
        return;
      }
      const shortDesc = this.newParam.shtDesc ?? '';
      const paramPayload = {
        ...this.newParam,
        recdId: recdId,
        parmCd: parmCd,
        paraType: recdId,
        paraCode: parmCd,
        lngDesc: desc,
        paraDesc: desc,
        descE: desc,
        shtDesc: shortDesc,
        shortDescE: shortDesc,
        status: this.newParam.status || 'A'
      };
      this.apiService.saveParameter(paramPayload).subscribe({
        next: () => {
          this.closeModal();
          this.apiService.getParameters(undefined, true).subscribe(d => this.parameters.set(d));
          this.apiService.getDesignations().subscribe(d => this.designations.set(d));
          this.apiService.getNationalities().subscribe(d => this.nationalities.set(d));
        },
        error: err => this.saveError.show('Failed to save parameter: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'pins') {
      if (!this.newPin.latitude || !this.newPin.longitude) {
        this.saveError.show('Latitude and Longitude are required.');
        return;
      }
      this.apiService.saveOfficeLocPin(this.newPin).subscribe({
        next: () => {
          this.closeModal();
          this.apiService.getOfficeLocPins().subscribe(d => this.pins.set(d));
        },
        error: err => this.saveError.show('Failed to save GPS pin: ' + (err.error?.message || err.message))
      });
    }
  }

  async deleteItem(tab: MasterTab, item: any): Promise<void> {
    if (tab === 'employees' && !this.employeeMasterChanges()) return;
    let title = 'Delete Record';
    let confirmMsg = 'Are you sure you want to delete this record?';
    if (tab === 'employees') {
      title = 'Delete Employee';
      const message = this.employeeDeletionDeactivates()
        ? "Mark Employee #{0} ({1}) inactive and keep their attendance history?"
        : "Are you sure you want to delete Employee #{0} ({1})?";
      confirmMsg = this.language.message(message, item.empNo, item.empName);
    } else if (tab === 'departments') {
      title = 'Delete Department';
      confirmMsg = this.language.message("Are you sure you want to delete Department \"{0}\"?", item.deptName);
    } else if (tab === 'companies') {
      title = 'Delete Company';
      confirmMsg = this.language.message("Are you sure you want to delete Company \"{0}\"?", item.companyName || item.compName);
    } else if (tab === 'locations') {
      title = 'Delete Location';
      confirmMsg = this.language.message("Are you sure you want to delete Location \"{0}\"?", item.locName || item.locDesc);
    } else if (tab === 'dept-locations') {
      const deptLocId = item.id || item.deptLocSeq || item.deptLocId;
      title = 'Delete Department Location';
      confirmMsg = this.language.message("Are you sure you want to delete Department Location mapping #{0}?", deptLocId);
    } else if (tab === 'shifts') {
      title = 'Remove Shift Allocation';
      confirmMsg = this.language.message("Are you sure you want to remove shift allocation for \"{0}\"?", item.empName || item.empNo);
    } else if (tab === 'parameters') {
      title = 'Delete System Parameter';
      confirmMsg = this.language.message("Are you sure you want to delete parameter \"{0}\"?", item.lngDesc || item.paraDesc);
    } else if (tab === 'parameter-types') {
      title = 'Delete Parameter Type';
      confirmMsg = this.language.message('Delete the empty parameter type {0}?', item.code);
    } else if (tab === 'pins') {
      title = 'Delete GPS Pin';
      confirmMsg = this.language.message("Are you sure you want to delete GPS Pin #{0}?", item.id || item.pinId);
    }

    const confirmed = await this.dialogService.confirm({
      title,
      message: confirmMsg,
      confirmText: tab === 'employees' && this.employeeDeletionDeactivates() ? 'Mark inactive' : 'Delete',
      cancelText: 'Cancel',
      variant: 'danger'
    });
    if (!confirmed) return;
    this.saveError.clear();

    if (tab === 'employees' && item.empNo) {
      this.apiService.deleteEmployee(item.empNo).subscribe({
        next: () => this.apiService.getEmployees().subscribe(d => this.employees.set(d)),
        error: err => this.saveError.show('Failed to delete employee: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'departments' && item.deptCode) {
      this.apiService.deleteDepartment(item.deptCode).subscribe({
        next: () => this.apiService.getDepartments().subscribe(d => this.departments.set(d)),
        error: err => this.saveError.show('Failed to delete department: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'companies' && item.compCd) {
      this.apiService.deleteCompany(item.compCd).subscribe({
        next: () => this.apiService.getCompanies().subscribe(d => this.companies.set(d)),
        error: err => this.saveError.show('Failed to delete company: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'locations' && item.locCode) {
      this.apiService.deleteLocation(item.locCode).subscribe({
        next: () => this.apiService.getLocations().subscribe(d => this.locations.set(d)),
        error: err => this.saveError.show('Failed to delete location: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'dept-locations') {
      const deptLocId = item.id || item.deptLocSeq || item.deptLocId;
      if (deptLocId) {
        this.apiService.deleteDeptLocation(deptLocId).subscribe({
          next: () => this.apiService.getDeptLocations(undefined, undefined, true).subscribe(d => this.deptLocations.set(d)),
          error: err => this.saveError.show('Failed to delete department location: ' + (err.error?.message || err.message))
        });
      }
    } else if (tab === 'shifts' && item.shiftId) {
      this.apiService.deleteShift(item.shiftId).subscribe({
        next: () => this.apiService.getShifts().subscribe(d => this.shifts.set(d)),
        error: err => this.saveError.show('Failed to delete shift: ' + (err.error?.message || err.message))
      });
    } else if (tab === 'parameters' || tab === 'parameter-types') {
      const recd = tab === 'parameter-types' ? item.code : item.recdId || item.paraType;
      const code = tab === 'parameter-types' ? TYPE_HEADER_CODE : item.parmCd || item.paraCode;
      if (recd && code) {
        this.apiService.deleteParameter(recd, code).subscribe({
          next: () => this.apiService.getParameters(undefined, true).subscribe(d => this.parameters.set(d)),
          error: err => this.saveError.show('Failed to delete parameter: ' + (err.error?.message || err.message))
        });
      }
    } else if (tab === 'pins') {
      const pinId = item.id || item.pinId;
      if (pinId) {
        this.apiService.deleteOfficeLocPin(pinId).subscribe({
          next: () => this.apiService.getOfficeLocPins().subscribe(d => this.pins.set(d)),
          error: err => this.saveError.show('Failed to delete GPS pin: ' + (err.error?.message || err.message))
        });
      }
    }
  }

  clearEmpFilters(): void {
    this.filterSearch.set('');
    this.empFilterDept.set(null);
    this.empFilterLoc.set(null);
    this.empFilterStatus.set('ALL');
    this.empFilterJrsr.set('ALL');
  }

  readonly filteredEmployees = computed(() => {
    let list = this.employees();

    // Text Search
    const query = this.filterSearch().trim().toLowerCase();
    if (query) {
      list = list.filter(e =>
        (e.empNo && e.empNo.toLowerCase().includes(query)) ||
        (e.empName && e.empName.toLowerCase().includes(query)) ||
        (e.arEmpName && e.arEmpName.toLowerCase().includes(query)) ||
        (e.email && e.email.toLowerCase().includes(query)) ||
        (e.mobile && String(e.mobile).includes(query)) ||
        (this.getDesigName(e.desigCode).toLowerCase().includes(query)) ||
        (this.getDeptName(e.deptCode).toLowerCase().includes(query)) ||
        (this.getLocName(e.locCode).toLowerCase().includes(query)) ||
        (this.getNationalityName(e.nationality).toLowerCase().includes(query))
      );
    }

    // Department Filter
    const dept = this.empFilterDept();
    if (dept !== null) {
      list = list.filter(e => e.deptCode === dept);
    }

    // Location Filter
    const loc = this.empFilterLoc();
    if (loc !== null) {
      list = list.filter(e => e.locCode === loc);
    }

    // Status Filter
    const status = this.empFilterStatus();
    if (status !== 'ALL') {
      const showActive = status === 'A';
      list = list.filter(employee => (employee.status === 'A') === showActive);
    }

    // Junior / Senior Filter
    const js = this.empFilterJrsr();
    if (js !== 'ALL') {
      list = list.filter(e => e.jrsrInd === js);
    }

    if (status === 'ALL') {
      return [...list].sort((first, second) => Number(second.status === 'A') - Number(first.status === 'A'));
    }
    return list;
  });

  filteredDepartments(): Department[] {
    const query = this.filterSearch().trim().toLowerCase();
    if (!query) return this.departments();
    return this.departments().filter(d =>
      String(d.deptCode).includes(query) ||
      (d.deptName && d.deptName.toLowerCase().includes(query)) ||
      (d.deptNameAr && d.deptNameAr.toLowerCase().includes(query))
    );
  }

  filteredCompanies(): Company[] {
    const query = this.filterSearch().trim().toLowerCase();
    if (!query) return this.companies();
    return this.companies().filter(c =>
      String(c.compCd || c.compCode).includes(query) ||
      ((c.companyName || c.compName || '').toLowerCase().includes(query))
    );
  }

  filteredLocations(): Location[] {
    const query = this.filterSearch().trim().toLowerCase();
    if (!query) return this.locations();
    return this.locations().filter(l =>
      String(l.locCode).includes(query) ||
      ((l.locName || l.locDesc || '').toLowerCase().includes(query)) ||
      (l.latitude && l.latitude.includes(query)) ||
      (l.longitude && l.longitude.includes(query))
    );
  }

  filteredDeptLocations(): DeptLocation[] {
    let list = this.deptLocations();
    const dept = this.deptLocFilterDept();
    if (dept !== null) {
      list = list.filter(dl => dl.deptCode === dept);
    }
    const query = this.filterSearch().trim().toLowerCase();
    if (query) {
      list = list.filter(dl =>
        String(dl.id).includes(query) ||
        this.getDeptName(dl.deptCode).toLowerCase().includes(query) ||
        this.getLocName(dl.locCode).toLowerCase().includes(query)
      );
    }
    return list;
  }

  filteredPins(): OfficeLocPin[] {
    const query = this.filterSearch().trim().toLowerCase();
    if (!query) return this.pins();
    return this.pins().filter(p =>
      String(p.id || p.pinId).includes(query) ||
      (p.deptName && p.deptName.toLowerCase().includes(query)) ||
      (p.locName && p.locName.toLowerCase().includes(query)) ||
      (p.latitude && String(p.latitude).includes(query)) ||
      (p.longitude && String(p.longitude).includes(query))
    );
  }

  private saveParameterType(): void {
    if (this.savingParameterType()) return;
    const editing = this.isEditMode();
    const code = this.parameterTypeForm.code.trim().toUpperCase();
    const name = this.parameterTypeForm.name.trim();
    if (!editing && !/^[A-Z0-9]{1,4}$/.test(code)) {
      this.saveError.show('Enter a record type code with 1 to 4 letters or digits.');
      return;
    }
    if (!name || name.length > 250) {
      this.saveError.show('Enter a parameter type name up to 250 characters.');
      return;
    }
    this.savingParameterType.set(true);
    this.apiService.saveParameterType(code, name, editing).subscribe({
      next: saved => {
        this.parameters.update(rows => [...rows.filter(row =>
          !((row.cntryCd ?? 1) === 1 && (row.recdId || row.paraType) === code && this.isTypeHeader(row))), saved]);
        this.savingParameterType.set(false);
        this.closeModal();
        this.saveSuccess.set('Parameter type saved.');
      },
      error: err => {
        this.savingParameterType.set(false);
        this.saveError.show(err.error?.message || 'The parameter type could not be saved. Refresh and try again.');
      }
    });
  }

  filteredParameters(): Parameter[] {
    let list = this.parameterEntries();
    const cat = this.paramCategory();
    if (cat) {
      list = list.filter(p => (p.recdId || p.paraType) === cat);
    }
    const query = this.filterSearch().toLowerCase();
    if (query) {
      list = list.filter(p =>
        (p.parmCd && p.parmCd.toLowerCase().includes(query)) ||
        (p.lngDesc && p.lngDesc.toLowerCase().includes(query)) ||
        (p.shtDesc && p.shtDesc.toLowerCase().includes(query)) ||
        (p.recdId && p.recdId.toLowerCase().includes(query))
      );
    }
    return list;
  }

  filteredShifts(): Shift[] {
    const query = this.filterSearch().toLowerCase();
    if (!query) return this.shifts();
    return this.shifts().filter(s =>
      (s.empNo && s.empNo.toLowerCase().includes(query)) ||
      (s.empName && s.empName.toLowerCase().includes(query)) ||
      (s.shiftGrpDesc && s.shiftGrpDesc.toLowerCase().includes(query))
    );
  }
}
