import { LanguageService } from '../i18n';
import { environment } from '../../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AccrualPreview, LeaveStatement, TeamCalendar, StaffingImpact,
  AttendanceException,
  YearEndRow,
  Company,
  Department,
  Location,
  DeptLocation,
  Parameter,
  Shift,
  Employee,
  Designation,
  NationalityItem,
  LiveDeptStatus,
  LeaveType,
  ApplicationLeaveType,
  LeaveEmployeeDetails,
  LeaveRequestDetails,
  LeaveBalanceMovement,
  LeaveApprovalWorkflow,
  LeaveRequestApprovalStep,
  LeaveBalance,
  LeaveBalanceRequest,
  LeaveAccrualLog,
  LeaveAccrualSchedule,
  LeaveResumptionRequest,
  LeaveApply,
  LeaveActionLog,
  AttendanceEntry,
  PunchCorrectionDraft,
  PunchCorrectionRequest,
  AttendanceOutage,
  AttendanceOutageDraft,
  AttendanceEnquiryItem,
  AttendanceReport,
  AttendanceReportType,
  AuditLogPage,
  UserRoleItem
} from '../models/models';

export interface LeaveWorkflowApprover {
  userId: string;
  empNo: string;
  name: string;
}

export interface Holiday {
  date: string;
  name: string;
  notes: string;
}

interface LeaveWorkflowConfiguration {
  approverUserIds: string[];
}

@Injectable({
  providedIn: 'root'
})
export class ApiService {
  private readonly baseUrl = `${environment.apiUrl}/api`;

  constructor(private http: HttpClient, private readonly language: LanguageService) {}

  getAuditLogs(filters: Record<string, string>): Observable<AuditLogPage> {
    return this.http.get<AuditLogPage>(`${this.baseUrl}/audit-logs`, { params: filters });
  }

  getPunchCorrections(queue = false): Observable<PunchCorrectionRequest[]> {
    return this.http.get<PunchCorrectionRequest[]>(`${this.baseUrl}/attendance/punch-corrections${queue ? '/queue' : ''}`);
  }

  requestPunchCorrection(draft: PunchCorrectionDraft): Observable<PunchCorrectionRequest> {
    return this.http.post<PunchCorrectionRequest>(`${this.baseUrl}/attendance/punch-corrections`, draft);
  }

  decidePunchCorrection(id: number, approve: boolean, note: string): Observable<PunchCorrectionRequest> {
    return this.http.put<PunchCorrectionRequest>(`${this.baseUrl}/attendance/punch-corrections/${id}/decision`, { approve, note });
  }

  getAttendanceOutages(): Observable<AttendanceOutage[]> {
    return this.http.get<AttendanceOutage[]>(`${this.baseUrl}/attendance/outages`);
  }

  saveAttendanceOutage(draft: AttendanceOutageDraft, id: number | null): Observable<AttendanceOutage> {
    const url = `${this.baseUrl}/attendance/outages`;
    return id === null ? this.http.post<AttendanceOutage>(url, draft)
      : this.http.put<AttendanceOutage>(`${url}/${id}`, draft);
  }

  removeAttendanceOutage(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/attendance/outages/${id}`);
  }

  // --- MASTERS ---
  getHolidays(): Observable<Holiday[]> {
    return this.http.get<Holiday[]>(`${this.baseUrl}/masters/holidays`);
  }

  saveHoliday(holiday: Holiday, originalDate: string | null): Observable<Holiday> {
    const url = `${this.baseUrl}/masters/holidays`;
    return originalDate ? this.http.put<Holiday>(`${url}/${originalDate}`, holiday)
      : this.http.post<Holiday>(url, holiday);
  }

  removeHoliday(date: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/holidays/${date}`);
  }

  getLeaveHolidayDates(): Observable<string[]> {
    return this.http.get<string[]>(`${this.baseUrl}/leave/holiday-dates`);
  }

  getCompanies(): Observable<Company[]> {
    return this.http.get<Company[]>(`${this.baseUrl}/masters/companies`);
  }

  saveCompany(company: Partial<Company>): Observable<Company> {
    return this.http.post<Company>(`${this.baseUrl}/masters/companies`, company);
  }

  deleteCompany(compCd: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/companies/${compCd}`);
  }

  getDepartments(): Observable<Department[]> {
    return this.http.get<Department[]>(`${this.baseUrl}/masters/departments`);
  }

  saveDepartment(dept: Partial<Department>): Observable<Department> {
    return this.http.post<Department>(`${this.baseUrl}/masters/departments`, dept);
  }

  deleteDepartment(deptCode: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/departments/${deptCode}`);
  }

  getLocations(): Observable<Location[]> {
    return this.http.get<Location[]>(`${this.baseUrl}/masters/locations`);
  }

  saveLocation(loc: Partial<Location>): Observable<Location> {
    return this.http.post<Location>(`${this.baseUrl}/masters/locations`, loc);
  }

  deleteLocation(locCode: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/locations/${locCode}`);
  }

  getDeptLocations(deptCode?: number, locCode?: number, includeInactive = false): Observable<DeptLocation[]> {
    let params = new HttpParams();
    if (deptCode) params = params.set('deptCode', deptCode.toString());
    if (locCode) params = params.set('locCode', locCode.toString());
    if (includeInactive) params = params.set('includeInactive', true);
    return this.http.get<DeptLocation[]>(`${this.baseUrl}/masters/dept-locations`, { params });
  }

  saveDeptLocation(mapping: Partial<DeptLocation>): Observable<DeptLocation> {
    return this.http.post<DeptLocation>(`${this.baseUrl}/masters/dept-locations`, mapping);
  }

  deleteDeptLocation(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/dept-locations/${id}`);
  }

  getParameters(type?: string, includeInactive = false): Observable<Parameter[]> {
    const url = type ? `${this.baseUrl}/masters/parameters/${type}` : `${this.baseUrl}/masters/parameters`;
    return this.http.get<Parameter[]>(url, { params: includeInactive ? { includeInactive: true } : {} });
  }

  getParameterTypes(): Observable<Parameter[]> {
    return this.http.get<Parameter[]>(`${this.baseUrl}/masters/parameters/types`);
  }

  getShiftGroups(): Observable<Parameter[]> {
    return this.http.get<Parameter[]>(`${this.baseUrl}/masters/shift-groups`);
  }

  saveParameter(param: Partial<Parameter>): Observable<Parameter> {
    return this.http.post<Parameter>(`${this.baseUrl}/masters/parameters`, param);
  }

  saveParameterType(code: string, name: string, editing: boolean): Observable<Parameter> {
    const url = `${this.baseUrl}/masters/parameter-types`;
    return editing
      ? this.http.put<Parameter>(`${url}/${encodeURIComponent(code)}`, { name })
      : this.http.post<Parameter>(url, { code, name });
  }

  deleteParameter(recdId: string, parmCd: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/parameters/${recdId}/${parmCd}`);
  }

  getShifts(): Observable<Shift[]> {
    return this.http.get<Shift[]>(`${this.baseUrl}/masters/shifts`);
  }

  saveShift(shift: Partial<Shift>): Observable<Shift> {
    return this.http.post<Shift>(`${this.baseUrl}/masters/shifts`, shift);
  }

  deleteShift(shiftId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/shifts/${shiftId}`);
  }

  getEmployeeMasterCapabilities(): Observable<{ employeeMasterChanges: boolean }> {
    return this.http.get<{ employeeMasterChanges: boolean }>(this.baseUrl + '/masters/employee-master/capabilities');
  }

  getEmployees(deptCode?: number, locCode?: number, empNo?: string, jrsrInd?: string): Observable<Employee[]> {
    let params = new HttpParams();
    if (deptCode) params = params.set('deptCode', deptCode);
    if (locCode) params = params.set('locCode', locCode);
    if (empNo) params = params.set('empNo', empNo);
    if (jrsrInd) params = params.set('jrsrInd', jrsrInd);
    return this.http.get<Employee[]>(`${this.baseUrl}/masters/employees`, { params });
  }

  saveEmployee(emp: Partial<Employee>): Observable<Employee> {
    return this.http.post<Employee>(`${this.baseUrl}/masters/employees`, emp);
  }

  deleteEmployee(empNo: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/masters/employees/${empNo}`);
  }

  getDesignations(): Observable<Designation[]> {
    return this.http.get<Designation[]>(`${this.baseUrl}/masters/designations`);
  }

  getNationalities(): Observable<NationalityItem[]> {
    return this.http.get<NationalityItem[]>(`${this.baseUrl}/masters/nationalities`);
  }

  // --- ATTENDANCE ---
  getLiveDeptStatus(date?: string): Observable<LiveDeptStatus[]> {
    let params = new HttpParams();
    if (date) {
      params = params.set('date', date);
    }
    return this.http.get<LiveDeptStatus[]>(`${this.baseUrl}/attendance/dept-status`, { params });
  }

  getManualEntries(empNo?: string, fromDate?: string, toDate?: string): Observable<AttendanceEntry[]> {
    let params = new HttpParams();
    if (empNo) params = params.set('empNo', empNo);
    if (fromDate) params = params.set('fromDate', fromDate);
    if (toDate) params = params.set('toDate', toDate);
    return this.http.get<AttendanceEntry[]>(`${this.baseUrl}/attendance/manual-entries`, { params });
  }

  saveManualEntry(entry: Partial<AttendanceEntry>): Observable<AttendanceEntry> {
    return this.http.post<AttendanceEntry>(`${this.baseUrl}/attendance/manual-entry`, entry);
  }

  deleteManualEntry(docNo: number): Observable<any> {
    return this.http.delete<any>(`${this.baseUrl}/attendance/manual-entries/${docNo}`);
  }

  getMobileRegistrations(empNo?: string): Observable<any[]> {
    let params = new HttpParams();
    if (empNo && empNo.trim()) params = params.set('empNo', empNo.trim());
    return this.http.get<any[]>(`${this.baseUrl}/attendance/mobile-registrations`, { params });
  }

  viewMobileRegistrationPin(empNo: string): Observable<{ pin: number }> {
    return this.http.get<{ pin: number }>(`${this.baseUrl}/attendance/mobile-registrations/${encodeURIComponent(empNo)}/pin`);
  }

  setMobilePunchesStopped(empNo: string, stopped: boolean, reason: string): Observable<void> {
    return this.http.put<void>(
      `${this.baseUrl}/attendance/mobile-registrations/${encodeURIComponent(empNo)}/punch-control`, { stopped, reason }
    );
  }

  resetMobileRegistration(id: number | string, reason?: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.baseUrl}/attendance/mobile-registrations/${id}/reset`, { reason });
  }

  deleteMobileRegistration(empNo: string, reason?: string): Observable<{ message: string }> {
    let params = new HttpParams();
    if (reason) params = params.set('reason', reason);
    return this.http.delete<{ message: string }>(`${this.baseUrl}/attendance/mobile-registrations/${empNo}`, { params });
  }

  // --- LEAVE MODULE ---
  getLeaveTypes(): Observable<LeaveType[]> {
    return this.http.get<LeaveType[]>(`${this.baseUrl}/leave/types`);
  }

  getApplicationLeaveTypes(): Observable<ApplicationLeaveType[]> {
    return this.http.get<ApplicationLeaveType[]>(`${this.baseUrl}/leave/application-types`);
  }

  getLeaveEmployeeDetails(empNo: string): Observable<LeaveEmployeeDetails> {
    return this.http.get<LeaveEmployeeDetails>(`${this.baseUrl}/leave/application-context`, { params: { empNo } });
  }

  getLeaveRequestDetails(id: number): Observable<LeaveRequestDetails> {
    return this.http.get<LeaveRequestDetails>(`${this.baseUrl}/leave/${id}/request-details`);
  }

  getLeaveRequestApprovalChain(id: number, type: LeaveApprovalWorkflow): Observable<LeaveRequestApprovalStep[]> {
    return this.http.get<LeaveRequestApprovalStep[]>(`${this.baseUrl}/leave/${id}/approval-chain`, { params: { type } });
  }

  getLeaveAttachment(id: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/leave/${id}/attachment`, { responseType: 'blob' });
  }

  getYearEndReview(year: number): Observable<YearEndRow[]> {
    return this.http.get<YearEndRow[]>(`${this.baseUrl}/leave/year-end`, { params: { year } });
  }

  approveYearEnd(row: YearEndRow, reason: string): Observable<void> {
    const { year, employeeId, sourceId, sourceVersion, targetId, targetVersion, difference } = row;
    return this.http.post<void>(`${this.baseUrl}/leave/year-end/approve`,
      { year, employeeId, sourceId, sourceVersion, targetId, targetVersion, difference, reason });
  }

  getLeaveBalances(empNo?: string, year?: number): Observable<LeaveBalance[]> {
    let params = new HttpParams();
    if (empNo) params = params.set('empNo', empNo);
    if (year) params = params.set('year', year.toString());
    return this.http.get<LeaveBalance[]>(`${this.baseUrl}/leave/balances`, { params });
  }

  getLeaveApplications(empNo?: string): Observable<LeaveApply[]> {
    let params = new HttpParams();
    if (empNo) params = params.set('empNo', empNo);
    return this.http.get<LeaveApply[]>(`${this.baseUrl}/leave/applications`, { params });
  }

  getPendingApprovals(): Observable<LeaveApply[]> {
    return this.http.get<LeaveApply[]>(`${this.baseUrl}/leave/pending-approvals`);
  }

  getLeaveWorkflowApprovers(): Observable<LeaveWorkflowApprover[]> {
    return this.http.get<LeaveWorkflowApprover[]>(`${this.baseUrl}/leave/workflow/approvers`);
  }

  getLeaveWorkflow(empSeq: number): Observable<LeaveWorkflowConfiguration> {
    return this.http.get<LeaveWorkflowConfiguration>(`${this.baseUrl}/leave/workflow/employees/${empSeq}`);
  }

  saveLeaveWorkflow(empSeq: number, approverUserIds: string[]): Observable<LeaveWorkflowConfiguration> {
    return this.http.put<LeaveWorkflowConfiguration>(`${this.baseUrl}/leave/workflow/employees/${empSeq}`, { approverUserIds });
  }

  applyLeave(application: Partial<LeaveApply>, attachment: File | null = null): Observable<LeaveApply> {
    if (!attachment) return this.http.post<LeaveApply>(`${this.baseUrl}/leave/apply`, application);
    const form = new FormData();
    form.append('request', new Blob([JSON.stringify(application)], { type: 'application/json' }));
    form.append('attachment', attachment);
    return this.http.post<LeaveApply>(`${this.baseUrl}/leave/apply`, form);
  }

  approveLeave(id: number, comments?: string): Observable<LeaveApply> {
    return this.http.post<LeaveApply>(`${this.baseUrl}/leave/${id}/approve`, { comments });
  }

  cancelOwnLeave(id: number): Observable<LeaveApply> {
    return this.http.post<LeaveApply>(`${this.baseUrl}/leave/${id}/cancel`, {});
  }

  rejectLeave(id: number, comments: string): Observable<LeaveApply> {
    return this.http.post<LeaveApply>(`${this.baseUrl}/leave/${id}/reject`, { comments });
  }

  getLeaveActionLogs(id: number): Observable<LeaveActionLog[]> {
    return this.http.get<LeaveActionLog[]>(`${this.baseUrl}/leave/${id}/action-logs`);
  }

  saveLeaveBalance(balance: LeaveBalanceRequest): Observable<LeaveBalance> {
    return this.http.post<LeaveBalance>(`${this.baseUrl}/leave/balances`, balance);
  }

  leaveStatement(year: number, empNo?: string): Observable<LeaveStatement> {
    const params: Record<string, string | number> = empNo ? {year, empNo} : {year};
    return this.http.get<LeaveStatement>(`${this.baseUrl}/leave/statement`, {params});
  }

  teamCalendar(month: string, department?: number): Observable<TeamCalendar> {
    let params = new HttpParams().set('month', month);
    if (department != null) params = params.set('department', department);
    return this.http.get<TeamCalendar>(`${this.baseUrl}/leave/calendar`, {params});
  }

  saveMinimum(department: number, minimum: number, expected: number): Observable<void> {
    return this.http.put<void>(`${this.baseUrl}/leave/calendar/${department}/minimum`, {minimum, expected});
  }

  staffingImpact(id: number): Observable<StaffingImpact> {
    return this.http.get<StaffingImpact>(`${this.baseUrl}/leave/${id}/staffing-impact`);
  }

  accrualPreview(month: string): Observable<AccrualPreview> {
    return this.http.get<AccrualPreview>(`${this.baseUrl}/leave/accrual/preview`, {params: {month}});
  }

  postAccrual(month: string, token: string): Observable<{ processedEmployees: number }> {
    return this.http.post<{ processedEmployees: number }>(`${this.baseUrl}/leave/accrual/post`, {month, token});
  }

  updateAnnualAccrualRate(monthlyAccrualDays: number): Observable<{ monthlyAccrualDays: number }> {
    return this.http.put<{ monthlyAccrualDays: number }>(`${this.baseUrl}/leave/accrual/rate`, { monthlyAccrualDays });
  }

  getLeaveAccrualSchedule(): Observable<LeaveAccrualSchedule> {
    return this.http.get<LeaveAccrualSchedule>(`${this.baseUrl}/leave/accrual/schedule`);
  }

  getLeaveAccrualLogs(empNo: string, year: number): Observable<LeaveAccrualLog[]> {
    const params = new HttpParams().set('empNo', empNo).set('year', year);
    return this.http.get<LeaveAccrualLog[]>(`${this.baseUrl}/leave/accrual/logs`, { params });
  }

  getLeaveBalanceHistory(empNo: string, year: number): Observable<LeaveBalanceMovement[]> {
    return this.http.get<LeaveBalanceMovement[]>(`${this.baseUrl}/leave/balance-history`, { params: { empNo, year } });
  }

  getPendingResumptions(): Observable<LeaveApply[]> {
    return this.http.get<LeaveApply[]>(`${this.baseUrl}/leave/pending-resumptions`);
  }

  submitLeaveResumption(leaveAppId: number, req: LeaveResumptionRequest): Observable<LeaveApply> {
    return this.http.post<LeaveApply>(`${this.baseUrl}/leave/${leaveAppId}/resumption`, req);
  }

  approveResumption(leaveAppId: number, remarks?: string, actualDays?: number): Observable<LeaveApply> {
    return this.http.post<LeaveApply>(`${this.baseUrl}/leave/${leaveAppId}/resumption/approve`, { remarks, actualDays });
  }

  rejectResumption(leaveAppId: number, remarks?: string): Observable<LeaveApply> {
    return this.http.post<LeaveApply>(`${this.baseUrl}/leave/${leaveAppId}/resumption/reject`, { remarks });
  }

  getLeavePrintPdf(id: number, resumption = false): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/leave/${id}/print`, { params: { resumption }, responseType: 'blob' });
  }

  // --- REPORTS & ENQUIRY ---
  getAttendanceEnquiry(
    empNo?: string,
    deptCode?: number,
    fromDate?: string,
    toDate?: string,
    locCode?: number,
    jrsrInd?: string
  ): Observable<AttendanceEnquiryItem[]> {
    let params = new HttpParams();
    if (empNo) params = params.set('empNo', empNo);
    if (deptCode) params = params.set('deptCode', deptCode.toString());
    if (locCode) params = params.set('locCode', locCode.toString());
    if (jrsrInd && jrsrInd !== 'A') params = params.set('jrsrInd', jrsrInd);
    if (fromDate) params = params.set('fromDate', fromDate);
    if (toDate) params = params.set('toDate', toDate);
    return this.http.get<AttendanceEnquiryItem[]>(`${this.baseUrl}/reports/enquiry`, { params });
  }

  getTransactionEnquiry(
    filterType: string,
    empNo?: string,
    deptCode?: number,
    fromDate?: string,
    toDate?: string,
    locCode?: number,
    jrsrInd?: string,
    background = false
  ): Observable<any[]> {
    let params = new HttpParams().set('filterType', filterType);
    if (background) params = params.set('background', 'true');
    if (empNo) params = params.set('empNo', empNo);
    if (deptCode) params = params.set('deptCode', deptCode.toString());
    if (locCode) params = params.set('locCode', locCode.toString());
    if (jrsrInd && jrsrInd !== 'A') params = params.set('jrsrInd', jrsrInd);
    if (fromDate) params = params.set('fromDate', fromDate);
    if (toDate) params = params.set('toDate', toDate);
    return this.http.get<any[]>(`${this.baseUrl}/reports/transactions`, { params });
  }

  getShiftByEmpNo(empNo: string): Observable<Shift> {
    return this.http.get<Shift>(`${this.baseUrl}/masters/shifts/${empNo}`);
  }

  getEmployeeByEmpNo(empNo: string): Observable<Employee> {
    return this.http.get<Employee>(`${this.baseUrl}/masters/employees/${empNo}`);
  }

  getAttendanceReport(type: AttendanceReportType, filters: Record<string, string>): Observable<AttendanceReport> {
    return this.http.get<AttendanceReport>(`${this.baseUrl}/reports/attendance`, { params: { ...filters, type } });
  }

  getAttendanceExceptions(fromDate: string, toDate: string): Observable<AttendanceException[]> {
    return this.http.get<AttendanceException[]>(`${this.baseUrl}/reports/attendance/exceptions`,
      { params: { fromDate, toDate } });
  }

  downloadAttendanceReport(type: AttendanceReportType, filters: Record<string, string>,
                           format: 'pdf' | 'excel', employeeIds: number[]): Observable<Blob> {
    return this.http.post(`${this.baseUrl}/reports/attendance/${format}`, employeeIds, {
      params: { ...filters, type, lang: this.language.language() }, responseType: 'blob'
    });
  }

  // --- ROLE MANAGEMENT ---
  getUserRoleDetails(empNo: string): Observable<UserRoleItem> {
    return this.http.get<UserRoleItem>(`${this.baseUrl}/attendance/users/${empNo}/role-details`);
  }

  getAllUserRoles(): Observable<UserRoleItem[]> {
    return this.http.get<UserRoleItem[]>(`${this.baseUrl}/attendance/users/roles`);
  }

  assignUserRole(empNo: string, role: number): Observable<{ message: string }> {
    return this.http.put<{ message: string }>(`${this.baseUrl}/attendance/users/${empNo}/role`, { role });
  }
}
