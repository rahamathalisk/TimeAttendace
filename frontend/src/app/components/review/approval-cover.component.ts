import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { ApiService, LeaveWorkflowApprover } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { AdminReviewService, ApprovalTask } from './admin-review.service';
import { kuwaitToday } from './kuwait-date';

@Component({
  selector:'app-approval-cover',
  imports:[FormsModule,TranslatePipe,DdMmYyyyPipe,DdMmYyyyDateInputDirective],
  templateUrl:'./approval-cover.component.html',
  styleUrls:['./review.scss','./operations.scss']
})
export class ApprovalCoverComponent implements OnInit {
  private readonly api = inject(AdminReviewService);
  private readonly directory = inject(ApiService);
  private readonly destroy = inject(DestroyRef);
  private readonly language = inject(LanguageService);
  private readonly dialog = inject(DialogService);
  private readonly success = inject(SuccessToastService);
  private readonly error = createErrorToast();
  readonly busy = signal(false);
  readonly tasks = signal<ApprovalTask[]>([]);
  readonly approvers = signal<LeaveWorkflowApprover[]>([]);
  readonly selected = signal<ApprovalTask | null>(null);
  readonly query = signal('');
  readonly overdue = signal(false);
  readonly visible = computed(() => {
    const q = this.query().trim().toLowerCase();
    return this.tasks().filter(t => (!this.overdue() || t.overdue)
      && ('#'+t.number+' '+t.employee+' #'+t.document+' '+this.name(t.responsible)).toLowerCase().includes(q));
  });
  readonly today = kuwaitToday();
  substitute = '';
  from = this.today;
  to = this.today;
  reason = '';

  ngOnInit(): void { this.load(); }
  name(user: string): string { return this.approvers().find(a => a.userId===user)?.name || user; }

  load(): void {
    this.selected.set(null);
    this.busy.set(true);
    forkJoin({tasks:this.api.approvals(),approvers:this.directory.getLeaveWorkflowApprovers()})
      .pipe(takeUntilDestroyed(this.destroy)).subscribe({
        next: result => { this.tasks.set(result.tasks); this.approvers.set(result.approvers); this.busy.set(false); },
        error: () => { this.tasks.set([]); this.busy.set(false); this.error.show('Could not load pending approvals.'); }
      });
  }

  select(task: ApprovalTask): void {
    this.selected.set(task);
    this.substitute = task.substitute || '';
    this.from = task.from && task.from >= this.today ? task.from : this.today;
    this.to = task.to && task.to >= this.from ? task.to : this.from;
    this.reason = '';
  }

  async act(task: ApprovalTask, action: 'REMIND' | 'ASSIGN' | 'REVOKE'): Promise<void> {
    const {substitute,from,to} = this, reason = this.reason.trim();
    if (this.busy() || (action !== 'REMIND' && (!reason || task !== this.selected()))) return;
    if (action === 'ASSIGN' && (!substitute || !from || !to || from < this.today || to < from)) return;
    const message = action === 'REMIND' ? this.language.message('Flag request #{0} in the inbox of {1}?',task.document,this.name(task.responsible))
      : action === 'REVOKE' ? this.language.message('Return request #{0} to {1}?',task.document,this.name(task.original))
      : this.language.message('Assign request #{0} to {1} from {2} to {3}?',task.document,this.name(substitute),from,to);
    if (!await this.dialog.confirmChange('update',message) || this.busy() || !this.tasks().includes(task)) return;
    this.busy.set(true);
    this.api.change(task,action,substitute,from,to,action==='REMIND'?'':reason).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: () => { this.success.show(action==='REMIND'?'Inbox reminder added.':'Approval assignment updated.'); this.load(); },
      error: err => { this.busy.set(false); this.error.show(err.error?.message || 'Refresh the approval list.'); }
    });
  }
}
