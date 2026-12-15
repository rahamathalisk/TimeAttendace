export interface AuditLogEntry {
  id: string;
  occurredAt: string;
  actor: string;
  employeeNo: string | null;
  type: string;
  recordKey: string;
  action: string;
  before: Record<string, unknown> | null;
  after: Record<string, unknown> | null;
  reason: string | null;
}

export interface AuditLogPage {
  entries: AuditLogEntry[];
  nextBeforeId: string | null;
}

export interface AuthResponse {
  /** Always null: the session token lives in an HttpOnly cookie that scripts cannot read. */
  accessToken?: string | null;
  tokenType?: string;
  sessionId: string;
  expiresAtMs: number;
  idleExpiresAtMs?: number;
  userId: string;
  empNo: string;
  name: string;
  role: number;
  roleName: string;
}

export interface User {
  userId: string;
  empNo: string;
  name: string;
  role: number;
  roleName: string;
  /** Non-secret session identifier used to tell sessions apart across tabs. */
  sessionId: string;
  expiresAt: number;
  idleExpiresAt?: number;
}

export interface UserProfile {
  name: string;
  email: string | null;
  mobile: string | null;
  photo: string | null;
}

export interface Company {
  compCd?: number;
  compCode?: number;
  cntryCd?: number;
  compName?: string;
  companyName?: string;
  companyNameAr?: string;
  companyShortName?: string;
  status?: string;
}

export interface Department {
  deptCode: number;
  cntryCd: number;
  deptName: string;
  deptNameAr?: string;
  deptShortName?: string;
  status?: string;
}

export interface Location {
  locCode: number;
  cntryCd?: number;
  locDesc?: string;
  locName?: string;
  locDescA?: string;
  locNameAr?: string;
  locShortName?: string;
  latitude?: string;
  longitude?: string;
  radius?: number;
  status?: string;
}

export interface DeptLocation {
  id?: number;
  deptLocSeq?: number;
  deptLocId?: number;
  cntryCd?: number;
  compCd?: number;
  deptCode: number;
  locCode: number;
  status?: string;
  deptName?: string;
  locName?: string;
}

export interface Parameter {
  cntryCd?: number;
  recdId?: string;
  parmCd?: string;
  lngDesc?: string;
  shtDesc?: string;
  string1?: string;
  string2?: string;
  string3?: string;
  string4?: string;
  number1?: number;
  number2?: number;
  number3?: number;
  number4?: number;
  date1Str?: string;
  date2Str?: string;
  date3Str?: string;
  date4Str?: string;
  paraCode?: string;
  paraType?: string;
  paraDesc?: string;
  paraDescAr?: string;
  status?: string;
}

export interface Shift {
  shiftId?: number;
  empNo: string;
  empSeq?: number;
  empName?: string;
  shiftCode1?: number;
  shift1From?: string;
  shift1To?: string;
  shift1FromStr?: string;
  shift1ToStr?: string;
  shift2From?: string;
  shift2To?: string;
  shift2FromStr?: string;
  shift2ToStr?: string;
  shift2InTime?: string;
  shift2OutTime?: string;
  graceInTime?: number;
  graceOutTime?: number;
  location?: number;
  locName?: string;
  deptCode?: number;
  deptName?: string;
  shiftGrp?: number;
  shiftGrpDesc?: string;
  workHours?: number;
  effectiveFrom?: string;
  status?: string;
  shiftCode?: string;
  shiftName?: string;
  inTime?: string;
  outTime?: string;
  gracePeriod?: number;
}

export interface Designation {
  desgCode: string;
  desgDesc: string;
  arDesgDesc?: string;
}

export interface NationalityItem {
  natCode: string;
  natDesc: string;
  arNatDesc?: string;
}

export interface Employee {
  empSeq?: number;
  empNo: string;
  cntryCd?: number;
  compCode?: number;
  compCd?: number;
  compName?: string;
  deptCode?: number;
  deptName?: string;
  locCode?: number;
  locName?: string;
  shiftCode?: string;
  shiftGrp?: number;
  shiftGrpCd?: number;
  shiftGrpDesc?: string;
  empName: string;
  arEmpName?: string;
  empNameAr?: string;
  gender?: string;
  desigCode?: string;
  desigName?: string;
  nationality?: string;
  nationalityCode?: string;
  nationalityName?: string;
  empStatus?: string;
  status?: string;
  mobile?: number;
  mobileNo?: string;
  email?: string;
  emailId?: string;
  doj?: string;
  joiningDate?: string;
  dob?: string;
  terminateDate?: string;
  jrsrInd?: string;
  photo?: string;
  photoBase64?: string;
  creBy?: string;
  creDate?: string;
  updBy?: string;
  updDate?: string;
}

export interface AttendanceEntry {
  entryId?: number;
  docNo?: number;
  empSeq: number;
  empNo: string;
  empName?: string;
  deptName?: string;
  entryDate: string;
  entryType: 'IN' | 'OUT' | 'PERMISSION' | 'OUT_DUTY';
  entryTime: string;
  entryTimeTo?: string;
  noOfHrs?: string | number;
  workLocation?: string;
  reason?: string;
  remarks?: string;
  status?: string;
}

export interface LiveDeptStatus {
  deptCode: number;
  deptName: string;
  totalEmployees: number;
  presentCount: number;
  onLeaveCount: number;
  absentCount: number;
}

export interface LeaveType {
  leaveTypeId: number;
  cntryCd: number;
  leaveCode: string;
  leaveName: string;
  leaveNameAr?: string;
  maxDaysPerYear: number;
  monthlyAccrualDays: number;
  isPaid: string;
  requiresAttachment: string;
  allowHalfDay: string;
  status: string;
}

export type ApplicationLeaveType = Pick<LeaveType, 'leaveTypeId' | 'leaveCode' | 'leaveName' | 'leaveNameAr' |
  'allowHalfDay' | 'isPaid' | 'maxDaysPerYear'>;

export interface LeaveEmployeeDetails {
  empNo: string;
  name: string;
  nameAr?: string;
  joiningDate?: string;
  grade?: string;
  title?: string;
  department?: string;
  location?: string;
  email?: string;
  mobile?: string;
  delegates: { empNo: string; name: string }[];
  approvalChain: { level: number; empNo?: string; name: string; nameAr?: string; available: boolean }[];
}

export type LeaveApprovalWorkflow = 'LEAVE' | 'RESUMPTION';

export interface LeaveRequestApprovalStep {
  level: number;
  empNo: string | null;
  name: string;
  nameAr: string | null;
  status: 'APPROVED' | 'PENDING' | 'WAITING' | 'REJECTED' | 'CANCELLED' | 'SKIPPED';
  decidedAt: string | null;
  comments?: string | null;
}

export interface LeaveRequestDetails {
  extensionDocumentNo?: number;
  employee?: Pick<LeaveEmployeeDetails, 'empNo' | 'name' | 'nameAr' | 'grade' | 'title' | 'department' | 'location'>;
  summary?: {
    documentNo: number;
    leaveName: string | null;
    leaveNameAr: string | null;
    status: string;
    reason: string | null;
    fromDate: string;
    toDate: string;
    lastWorkingDay: string;
    expectedResumptionDate: string;
    weeklyHolidays: number;
    officialHolidays: number;
    paidDays: number;
    unpaidDays: number;
    requestedDays: number;
    entitlement: number | null;
    usedDays: number | null;
    pendingDays: number | null;
    availableDays: number | null;
    actualResumptionDate: string | null;
    resumptionStatus: string | null;
    resumptionRemarks: string | null;
  };
  travellingAbroad: boolean;
  email?: string;
  mobile?: string;
  address?: string;
  phone?: string;
  delegate?: string;
  comments?: string;
  attachmentName?: string;
}

export interface LeaveBalanceMovement {
  id: number;
  applicationId: number;
  documentNo: number | null;
  leaveType: string | null;
  event: string;
  from: string;
  to: string;
  resumedOn: string | null;
  fridays: number;
  fridayCredit: number;
  requestedDays: number;
  actualDays: number | null;
  before: { used: number; pending: number; available: number };
  after: { used: number; pending: number; available: number };
  actor: string;
  recordedAt: string;
}

export interface LeaveAccrualSchedule {
  monthlyCron: string;
  dailyCron: string;
  nextRun: string | null;
  lastRun: { completedAt: string; accrualMonth: string; processedEmployees: number } | null;
}

export interface LeaveBalance {
  version: number;
  autoCarry: boolean;
  balanceId: number;
  cntryCd: number;
  empSeq: number;
  empNo: string;
  leaveTypeId: number;
  leaveYear: number;
  openingBalance: number;
  accruedDays: number;
  entitledDays: number;
  usedDays: number;
  pendingDays: number;
  excessDays?: number;
  lastAccrualMonth?: string;
  balanceDays: number;
  leaveCode?: string;
  leaveName?: string;
  status: string;
}

export interface LeaveApply {
  leaveAppId?: number;
  docNo?: number;
  cntryCd?: number;
  empSeq?: number;
  empNo: string;
  empName?: string;
  deptName?: string;
  leaveTypeId: number;
  leaveCode?: string;
  leaveName?: string;
  fromDate: string;
  toDate: string;
  totalDays: number;
  isHalfDay: string;
  halfDayType?: string;
  halfDayPeriod?: string;
  extensionOf?: number;
  travellingAbroad?: boolean;
  contactEmail?: string;
  contactMobile?: string;
  contactAddress?: string;
  delegateEmpNo?: string;
  comments?: string;
  reason: string;
  contactPhone?: string;
  attachmentPath?: string;
  status?: string;
  approvalStatus?: string;
  approvalReminder?: boolean;
  approvalOverdue?: boolean;
  workflowStep?: number;
  workflowStepCount?: number;
  approvedBy?: string;
  approvedDt?: string;
  approverRemarks?: string;
  resumptionDate?: string;
  resumptionRemarks?: string;
  resumptionStatus?: string;
  resumptionApprovedBy?: string;
  resumptionApprovedDt?: string;
  actualDays?: number;
  creDt?: string;
}

export interface LeaveBalanceRequest {
  expectedVersion?: number;
  empNo: string;
  leaveTypeId: number;
  leaveYear: number;
  openingBalance?: number;
  entitledDays?: number;
  accruedDays?: number;
  usedDays?: number;
  setupType?: string;
  remarks?: string;
}

export interface LeaveAccrualLog {
  accrualId: number;
  empSeq: number;
  empNo: string;
  empName?: string;
  leaveTypeId: number;
  leaveCode?: string;
  leaveYear: number;
  accrualMonth?: string;
  accrualType: string;
  daysAdded: number;
  daysCredited: number;
  daysIgnoredAbove90: number;
  balanceBefore: number;
  balanceAfter: number;
  totalExcessTracked: number;
  remarks?: string;
  creBy?: string;
  creDt?: string;
}

export interface LeaveResumptionRequest {
  resumptionDate: string;
  remarks?: string;
  action?: string;
  actualDays?: number;
}

export interface LeaveActionLog {
  actionLogId: number;
  leaveAppId: number;
  actionType: string;
  actionBy: string;
  actionByName: string;
  actionDt: string;
  prevStatus: string;
  newStatus: string;
  comments?: string;
}

export interface AttendanceEnquiryItem {
  empNo: string;
  empName: string;
  deptName: string;
  attendDate: string;
  dayName?: string;
  inTime?: string;
  outTime?: string;
  workHours?: string;
  totalHours?: number;
  lateMinutes?: number;
  lateStr?: string;
  earlyMinutes?: number;
  earlyStr?: string;
  permHours?: string;
  dutyHours?: string;
  overtime?: string;
  status: string;
  leaveCode?: string;
}

export interface AttendanceTransactionItem {
  docNo?: number;
  empNo: string;
  empName?: string;
  deptName?: string;
  date: string;
  time?: string;
  fromTime?: string;
  toTime?: string;
  noOfHrs?: string | number;
  type: string;
  device?: string;
  latitude?: string;
  longitude?: string;
  locationAddress?: string;
  workLocation?: string;
  reason?: string;
}

export interface UserRoleItem {
  empNo: string;
  userId: string;
  empName: string;
  designation: string;
  department: string;
  role: number; // 1 = User / Employee, 2 = Admin, 3 = Manager
  roleName: string; // 'User' | 'Manager' | 'Admin'
  status?: string;
  updBy?: string;
  updDt?: string;
}
export type AttendanceReportType = 'DETAIL' | 'SHORTAGE';

export interface PunchCorrectionDraft {
  date: string;
  time: string;
  direction: 'IN' | 'OUT';
  reason: string;
}

export interface PunchCorrectionRequest extends PunchCorrectionDraft {
  id: number;
  employeeNumber: string;
  employeeName: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'REVERSED';
  decisionNote: string | null;
  decidedBy: string | null;
}

export type AttendanceOutageCause = 'NETWORK' | 'APPLICATION' | 'DEVICE' | 'OTHER';

export interface AttendanceOutageDraft {
  date: string;
  scope: 'ALL' | 'EMPLOYEE';
  employeeId: number | null;
  cause: AttendanceOutageCause;
  remarks: string;
}

export interface AttendanceOutage extends Omit<AttendanceOutageDraft, 'scope'> {
  id: number;
  employeeNumber: string | null;
  employeeName: string | null;
}

export interface AttendanceReportTotals {
  scheduled: number;
  attended: number;
  late: number;
  authorized: number;
  shortage: number;
}

export interface AttendanceReportDay extends AttendanceReportTotals {
  graceWaived?: number;
  approvedCorrections?: { direction: 'IN' | 'OUT'; time: string }[];
  outageCause?: string | null;
  remarks?: string | null;
  date: string;
  shift: string;
  inTime: string;
  outTime: string;
  firstOut: string;
  secondIn: string;
  secondOut: string;
  inLocation?: string;
  outLocation?: string;
  status: string;
}

export interface AttendanceReport {
  type: AttendanceReportType;
  from: string;
  to: string;
  totals: AttendanceReportTotals;
  employees: {
    employee: { id: number; number: string; name: string; company?: string; department?: string; jobTitle?: string; grade?: string };
    days: AttendanceReportDay[];
    totals: AttendanceReportTotals;
  }[];
}

export interface AttendanceException {
  number: string;
  name: string;
  date: string;
  shift: string | null;
  inTime: string | null;
  outTime: string | null;
  attended: number | null;
  shortage: number | null;
  issues: string[];
  requests: number[];
}

export interface YearEndRow {
  year: number;
  employeeId: number;
  number: string;
  name: string;
  sourceId: number;
  sourceVersion: number;
  targetId: number | null;
  targetVersion: number | null;
  closing: number;
  opening: number | null;
  difference: number | null;
  automatic: boolean;
  pending: number;
  returnsDue: number;
  heldFridays: number;
  state: string;
}

export interface StatementLine {
  at: string | null;
  event: string;
  month: string | null;
  applicationId: number | null;
  document: number | null;
  from: string | null;
  to: string | null;
  used: number;
  pending: number;
  fridayCredit: number;
  ignored: number;
  change: number;
  running: number;
}

export interface StatementAccount {
  code: string;
  name: string;
  arabicName: string | null;
  opening: number;
  accrued: number;
  used: number;
  pending: number;
  available: number;
  reconstructed: boolean;
  lines: StatementLine[];
}

export interface LeaveStatement {
  number: string;
  name: string;
  year: number;
  accounts: StatementAccount[];
}

export interface TeamDay {
  date: string;
  holiday: string | null;
  working: boolean;
  teamSize: number;
  available: number;
  overlap: boolean;
  belowMinimum: boolean;
  away: { name: string; period: string }[];
}

export interface TeamCalendar {
  department: number;
  name: string;
  minimum: number;
  days: TeamDay[];
}

export interface StaffingImpact {
  minimum: number;
  overlaps: number;
  shortages: string[];
  lowest: number | null;
}

export interface AccrualPreview {
  month: string;
  rate: number;
  outstanding: number;
  credit: number;
  ignored: number;
  token: string;
  people: { id: number; number: string; name: string; reason: string; eligible: boolean; posted: boolean;
    before: number; credit: number; ignored: number; after: number }[];
  months: { month: string; status: string; posted: number; outstanding: number }[];
  runs: { source: string; result: string; recorded: string; actor: string; processed: number }[];
  schedule: LeaveAccrualSchedule;
}
