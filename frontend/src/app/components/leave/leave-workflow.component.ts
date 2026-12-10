import { createErrorToast } from '../../core/services/error-toast.service';
import { TranslatePipe } from '../../core/i18n';
import { Component, OnInit, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { ChartBar, SummaryChartComponent } from '../summary-chart/summary-chart.component';
import { Employee } from '../../core/models/models';
import { ApiService, LeaveWorkflowApprover } from '../../core/services/api.service';

@Component({
  selector: 'app-leave-workflow',
  standalone: true,
  imports: [TranslatePipe, FormsModule, SummaryChartComponent],
  templateUrl: './leave-workflow.component.html',
  styleUrl: './leave-workflow.component.scss'
})
export class LeaveWorkflowComponent implements OnInit {
  readonly employees = signal<Employee[]>([]);
  readonly approvers = signal<LeaveWorkflowApprover[]>([]);
  readonly employeeSearch = signal('');
  readonly selectedEmployee = signal<number | null>(null);
  readonly levels = signal<string[]>([]);
  private readonly savedLevels = signal<string[]>([]);
  private readonly drafts = new Map<number, string[]>();
  readonly listsReady = signal(false);
  readonly loadingLists = signal(false);
  readonly ready = signal(false);
  readonly busy = signal(false);
  private readonly error = createErrorToast();
  readonly success = signal('');
  readonly employee = computed(() => this.employees().find(e => e.empSeq === this.selectedEmployee()));
  readonly matchingEmployees = computed(() => {
    const query = this.employeeSearch().trim().toLowerCase();
    return this.employees().filter(e => e.empNo.toLowerCase().includes(query) || e.empName?.toLowerCase().includes(query));
  });
  readonly employeeOptions = computed(() => {
    const matches = this.matchingEmployees();
    const selected = this.employee();
    return selected && !matches.includes(selected) ? [selected, ...matches] : matches;
  });
  readonly eligibleApprovers = computed(() => {
    const employee = this.employee();
    return this.approvers().filter(a => a.empNo.toLowerCase() !== employee?.empNo.toLowerCase());
  });
  readonly eligibleIds = computed(() => new Set(this.eligibleApprovers().map(a => a.userId)));
  readonly coverageChart = computed<ChartBar[]>(() => {
    const assigned = this.levels().filter(id => this.eligibleIds().has(id)).length;
    return [
      { label: 'Assigned', value: assigned, tone: 'teal' },
      { label: 'Needs approver', value: this.levels().length - assigned, tone: 'amber' }
    ];
  });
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

  constructor(private api: ApiService) {}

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
    this.success.set('');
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

  remove(index: number): void {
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
    this.success.set('');
    this.error.clear();
  }

  save(): void {
    const empSeq = this.selectedEmployee();
    if (empSeq == null || this.busy() || !this.ready() || !this.dirty() || !this.canSave()) return;
    this.busy.set(true);
    this.error.clear();
    this.success.set('');
    this.api.saveLeaveWorkflow(empSeq, this.levels()).subscribe({
      next: config => {
        this.levels.set(config.approverUserIds);
        this.savedLevels.set(config.approverUserIds);
        this.drafts.delete(empSeq);
        this.success.set('Approval hierarchy saved.');
        this.busy.set(false);
      },
      error: err => {
        this.error.show(err.error?.message || 'Could not save the approval hierarchy.');
        this.busy.set(false);
      }
    });
  }
}
