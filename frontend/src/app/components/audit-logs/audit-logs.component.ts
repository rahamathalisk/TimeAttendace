import { createErrorToast } from '../../core/services/error-toast.service';
import { TranslatePipe } from '../../core/i18n';
import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { AuditLogEntry, AuditLogPage } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';

const TYPES: Record<string, string> = {
  ATTENDANCE_ADJUSTMENT: 'Attendance adjustment', COMPANY: 'Company', DEPARTMENT: 'Department',
  ATTENDANCE_OUTAGE: 'Attendance outage',
  PUNCH_CORRECTION_REQUEST: 'Punch correction request',
  APPROVAL_COVER: 'Approval Reminders & Delegation',
  MONTH_SIGNOFF: 'Monthly Attendance Sign-off',
  BULK_SETUP: 'Bulk Setup',
  LEAVE_STAFFING: 'Minimum staffing',
  LEAVE_ACCRUAL_RATE: 'Leave accrual rate',
  DEPARTMENT_LOCATION: 'Department location', EMPLOYEE: 'Employee Master', GPS_PIN: 'GPS pin',
  HOLIDAY: 'Holiday', LEAVE_BALANCE: 'Leave balance', LEAVE_WORKFLOW: 'Leave approval hierarchy',
  LOCATION: 'Location', MOBILE_REGISTRATION: 'Mobile registration', PARAMETER: 'Parameter',
  SHIFT: 'Shift', USER_ACCOUNT: 'User account', USER_PROFILE: 'User profile', USER_ROLE: 'User role'
};
const ACTIONS: Record<string, string> = {
  ASSIGN: 'Assigned substitute', REVOKE: 'Delegation revoked', REMIND: 'Reminder',
  IMPORT: 'Imported', SIGN: 'Signed', REOPEN: 'Reopened',
  CREATE: 'Created', UPDATE: 'Updated', DELETE: 'Deleted', RESET: 'Reset',
  PASSWORD_CHANGE: 'Password changed', PASSWORD_RESET: 'Password reset', PIN_VIEW: 'PIN viewed',
  STOP_PUNCHES: 'Mobile punches stopped', RESUME_PUNCHES: 'Mobile punches resumed',
  SUBMIT: 'Submitted', APPROVE: 'Approved', REJECT: 'Rejected', REVERSE: 'Reversed'
};
const FIELD_LABELS: Record<string, string> = {
  EMPNO: 'Employee number', EmpNo: 'Employee number', EmpName: 'Employee name',
  TRNT_DT: 'Attendance date', TRNT_TIME: 'Punch / start time', TRNT_TIME_TO: 'End time',
  TRNT_TYPE: 'Adjustment type', PhotoChecksum: 'Photo checksum'
};

function displayValue(value: unknown): string {
  if (value === undefined || value === null || value === '') return '—';
  return typeof value === 'object' ? JSON.stringify(value, null, 2) : String(value);
}

@Component({
  selector: 'app-audit-logs',
  imports: [TranslatePipe, DatePipe, FormsModule, DdMmYyyyDateInputDirective],
  templateUrl: './audit-logs.component.html',
  styleUrl: './audit-logs.component.scss'
})
export class AuditLogsComponent {
  private readonly api = inject(ApiService);
  private readonly destroyRef = inject(DestroyRef);
  readonly types = Object.entries(TYPES);
  readonly actions = Object.entries(ACTIONS);
  readonly page = signal<AuditLogPage | null>(null);
  readonly selected = signal<AuditLogEntry | null>(null);
  readonly loading = signal(false);
  private readonly error = createErrorToast();
  filters = { employee: '', from: '', to: '', type: '', action: '' };
  private applied: Record<string, string> = {};
  private cursors: Array<string | null> = [null];
  readonly pageNumber = signal(1);
  readonly fields = computed(() => {
    const entry = this.selected();
    if (!entry) return [];
    const before = entry.before ?? {};
    const after = entry.after ?? {};
    const fields = Array.from(new Set([...Object.keys(before), ...Object.keys(after)]))
      .map(key => ({
        key,
        label: FIELD_LABELS[key] ?? key.replaceAll('_', ' '),
        before: displayValue(before[key]),
        after: displayValue(after[key]),
        changed: JSON.stringify(before[key]) !== JSON.stringify(after[key])
      }));
    return fields.sort((left, right) => Number(right.changed) - Number(left.changed));
  });

  constructor() {
    this.load([null], {});
  }

  typeLabel(type: string): string { return TYPES[type] ?? type; }
  actionLabel(action: string): string { return ACTIONS[action] ?? action; }

  apply(): void {
    if (this.filters.from && this.filters.to && this.filters.from > this.filters.to) {
      this.error.show('From date must be on or before To date.');
      return;
    }
    const applied = Object.fromEntries(Object.entries(this.filters)
      .map(([key, value]) => [key, value.trim()]).filter(([, value]) => value));
    this.load([null], applied);
  }

  clear(): void {
    this.filters = { employee: '', from: '', to: '', type: '', action: '' };
    this.apply();
  }

  next(): void {
    const cursor = this.page()?.nextBeforeId;
    if (cursor) this.load([...this.cursors, cursor], this.applied);
  }

  previous(): void {
    if (this.cursors.length > 1) this.load(this.cursors.slice(0, -1), this.applied);
  }

  private load(cursors: Array<string | null>, applied: Record<string, string>): void {
    if (this.loading()) return;
    this.error.clear();
    this.loading.set(true);
    const beforeId = cursors.at(-1);
    this.api.getAuditLogs(beforeId ? { ...applied, beforeId } : applied).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))
    ).subscribe({
      next: page => {
        this.cursors = cursors;
        this.applied = applied;
        this.pageNumber.set(cursors.length);
        this.page.set(page);
        this.selected.set(null);
      },
      error: response => this.error.show(response.status === 403
        ? 'Administrator access is required to read audit logs.'
        : 'Could not load audit logs. Try applying the filters again.')
    });
  }
}
