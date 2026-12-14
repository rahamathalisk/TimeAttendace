import { DialogService } from '../../core/services/dialog.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { TranslatePipe } from '../../core/i18n';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import Aura from '@primeng/themes/aura';
import { PrimeNG } from 'primeng/config';
import { SelectModule } from 'primeng/select';
import { forkJoin } from 'rxjs';
import { Employee } from '../../core/models/models';
import { ApiService, LeaveWorkflowApprover } from '../../core/services/api.service';

@Component({
  selector: 'app-leave-workflow',
  standalone: true,
  imports: [TranslatePipe, FormsModule, SelectModule],
  templateUrl: './leave-workflow.component.html',
  styleUrl: './leave-workflow.component.scss'
})
export class LeaveWorkflowComponent implements OnInit {
  readonly employees = signal<Employee[]>([]);
  readonly approvers = signal<LeaveWorkflowApprover[]>([]);
  readonly selectedEmployee = signal<number | null>(null);
  readonly levels = signal<string[]>([]);
  private readonly savedLevels = signal<string[]>([]);
  private readonly drafts = new Map<number, string[]>();
  readonly listsReady = signal(false);
  readonly loadingLists = signal(false);
  readonly ready = signal(false);
  readonly busy = signal(false);
  private readonly error = createErrorToast();
  private readonly dialog = inject(DialogService);
  private readonly successToast = inject(SuccessToastService);
  readonly employee = computed(() => this.employees().find(e => e.empSeq === this.selectedEmployee()));
  readonly employeeOptions = computed(() => this.employees().map(employee => ({
    ...employee,
    label: `${employee.empName} · #${employee.empNo}`
  })));
  readonly eligibleApprovers = computed(() => {
    const employee = this.employee();
    return this.approvers().filter(a => a.empNo.toLowerCase() !== employee?.empNo.toLowerCase());
  });
  readonly eligibleIds = computed(() => new Set(this.eligibleApprovers().map(a => a.userId)));
  readonly canSave = computed(() => {
    const levels = this.levels();
    return levels.every(id => this.eligibleIds().has(id)) && new Set(levels).size === levels.length;
  });
  readonly canAdd = computed(() => this.ready() && !this.busy()
    && this.levels().length < Math.min(20, this.eligibleApprovers().length));
  readonly dirty = computed(() => {
    const saved = this.savedLevels();
    return this.levels().length !== saved.length || this.levels().some((id, index) => id !== saved[index]);
  });

  constructor(private api: ApiService) {
    inject(PrimeNG).setConfig({ theme: { preset: Aura, options: { darkModeSelector: false } } });
  }

  ngOnInit(): void {
    this.loadOptions();
  }

  loadOptions(): void {
    this.error.clear();
    this.loadingLists.set(true);
    forkJoin({ employees: this.api.getEmployees(), approvers: this.api.getLeaveWorkflowApprovers() }).subscribe({
      next: ({ employees, approvers }) => {
        this.employees.set(employees.filter(e => e.empSeq && e.status === 'A'));
        this.approvers.set(approvers);
        this.listsReady.set(true);
        this.loadingLists.set(false);
      },
      error: () => {
        this.error.show('Could not load employees and approvers.');
        this.loadingLists.set(false);
      }
    });
  }

  open(empSeq: number | null): void {
    if (this.busy()) return;
    const current = this.selectedEmployee();
    if (current !== null && this.ready()) {
      if (this.dirty()) this.drafts.set(current, this.levels());
      else this.drafts.delete(current);
    }
    this.selectedEmployee.set(empSeq);
    this.levels.set([]);
    this.savedLevels.set([]);
    this.ready.set(false);
    this.error.clear();
    if (empSeq == null) return;
    this.busy.set(true);
    this.api.getLeaveWorkflow(empSeq).subscribe({
      next: config => {
        this.savedLevels.set(config.approverUserIds);
        this.levels.set(this.drafts.get(empSeq) ?? config.approverUserIds);
        this.ready.set(true);
        this.busy.set(false);
      },
      error: () => {
        this.error.show('Could not load this employee’s workflow.');
        this.busy.set(false);
      }
    });
  }

  add(): void {
    if (this.canAdd()) this.edit([...this.levels(), '']);
  }

  async remove(index: number): Promise<void> {
    if (!await this.dialog.confirmChange('delete', 'Remove this approval level from the draft?')) return;
    this.edit(this.levels().filter((_, i) => i !== index));
  }

  setLevel(index: number, userId: string): void {
    this.edit(this.levels().map((value, i) => i === index ? userId : value));
  }

  move(index: number, offset: number): void {
    const levels = [...this.levels()];
    const adjacent = index + offset;
    [levels[index], levels[adjacent]] = [levels[adjacent], levels[index]];
    this.edit(levels);
  }

  discard(): void {
    const empSeq = this.selectedEmployee();
    if (empSeq !== null) this.drafts.delete(empSeq);
    this.edit(this.savedLevels());
  }

  private edit(levels: string[]): void {
    this.levels.set(levels);
    this.error.clear();
  }

  async save(): Promise<void> {
    const empSeq = this.selectedEmployee();
    if (empSeq == null || this.busy() || !this.ready() || !this.dirty()) return;
    if (!this.canSave()) {
      this.error.show('Select an approver for every approval level.');
      return;
    }
    if (!await this.dialog.confirmChange('update', 'Save these approval levels?')) return;
    this.busy.set(true);
    this.error.clear();
    this.api.saveLeaveWorkflow(empSeq, this.levels()).subscribe({
      next: config => {
        this.levels.set(config.approverUserIds);
        this.savedLevels.set(config.approverUserIds);
        this.drafts.delete(empSeq);
        this.successToast.show('Approval hierarchy saved.');
        this.busy.set(false);
      },
      error: err => {
        this.error.show(err.error?.message || 'Could not save the approval hierarchy.');
        this.busy.set(false);
      }
    });
  }
}
