import { DialogService } from '../../core/services/dialog.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { ChangeDetectorRef, Component, OnInit, signal, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { UserRoleItem } from '../../core/models/models';

@Component({
  selector: 'app-roles',
  standalone: true,
  imports: [TranslatePipe, CommonModule, FormsModule, DdMmYyyyPipe],
  templateUrl: './roles.component.html',
  styleUrls: ['./roles.component.scss']
})
export class RolesComponent implements OnInit {
  private readonly language = inject(LanguageService);
  // All Users List
  allUsers = signal<UserRoleItem[]>([]);
  isLoadingList = signal<boolean>(false);

  // Filter Bar State (matching Employee Master filter bar)
  searchFilter = signal<string>('');
  deptFilter = signal<string>('ALL');
  roleFilter = signal<string>('ALL');

  // Modal & Form State
  showModal = signal<boolean>(false);
  isEditFromRow = signal<boolean>(false);
  searchEmpNo = signal<string>('');
  isValidating = signal<boolean>(false);
  isSaving = signal<boolean>(false);

  // Selected Employee Details
  selectedUser = signal<UserRoleItem | null>(null);
  selectedRole = signal<number>(1);

  // Messages
  private readonly successToast = inject(SuccessToastService);
  private readonly dialog = inject(DialogService);
  private readonly modalError = createErrorToast();
  accountDialog = signal<'register' | 'password' | null>(null);
  accountForm = { empNo: '', userId: '', name: '', email: '', mobile: '', password: '', confirmPassword: '' };

  // Distinct departments from loaded users for filter dropdown
  departmentsList = computed(() => {
    const set = new Set<string>();
    for (const u of this.allUsers()) {
      if (u.department && u.department !== '-') {
        set.add(u.department);
      }
    }
    return Array.from(set).sort();
  });

  // Filtered List
  filteredUsers = computed(() => {
    const query = this.searchFilter().trim().toLowerCase();
    const dept = this.deptFilter();
    const role = this.roleFilter();

    return this.allUsers().filter(u => {
      if (dept !== 'ALL' && u.department !== dept) {
        return false;
      }
      if (role !== 'ALL' && String(u.role || 1) !== role) {
        return false;
      }
      if (!query) return true;
      return (
        (u.empNo && String(u.empNo).toLowerCase().includes(query)) ||
        (u.userId && u.userId.toLowerCase().includes(query)) ||
        (u.empName && u.empName.toLowerCase().includes(query)) ||
        (u.department && u.department.toLowerCase().includes(query)) ||
        (u.designation && u.designation.toLowerCase().includes(query)) ||
        (u.roleName && u.roleName.toLowerCase().includes(query))
      );
    });
  });
  constructor(
    private apiService: ApiService,
    public authService: AuthService,
    private route: ActivatedRoute,
    private router: Router,
    private changeDetector: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.loadAllRoles();
    this.route.queryParamMap.subscribe(params => {
      const action = params.get('action');
      if (action === 'register' || action === 'password') this.openAccountDialog(action);
      else if (action === 'role') this.openAssignModal();
      else return;
      void this.router.navigate([], {
        relativeTo: this.route, queryParams: { action: null }, queryParamsHandling: 'merge', replaceUrl: true
      });
    });
  }

  openAccountDialog(action: 'register' | 'password', userId = ''): void {
    this.closeModal();
    this.accountForm = { empNo: '', userId, name: '', email: '', mobile: '', password: '', confirmPassword: '' };
    this.accountDialog.set(action);
  }

  closeAccountDialog(): void {
    if (this.isSaving()) return;
    this.accountDialog.set(null);
    this.accountForm = { empNo: '', userId: '', name: '', email: '', mobile: '', password: '', confirmPassword: '' };
    this.modalError.clear();
  }

  prefillEmployee(): void {
    const empNo = this.accountForm.empNo.trim();
    if (!empNo) return;
    this.authService.validateEmpForRegistration(empNo).subscribe(result => {
      if (this.accountDialog() !== 'register' || this.accountForm.empNo.trim() !== empNo) return;
      if (!this.accountForm.name) this.accountForm.name = result.empName || '';
      if (!this.accountForm.email) this.accountForm.email = result.email || '';
      if (!this.accountForm.mobile) this.accountForm.mobile = result.mobile || '';
      this.modalError.show(result.alreadyRegistered ? 'An account already exists. Use Change / Reset Password.' : '');
      this.changeDetector.markForCheck();
    });
  }

  async saveAccount(): Promise<void> {
    const mode = this.accountDialog();
    const { empNo, userId, name, email, mobile, password, confirmPassword } = this.accountForm;
    if (!mode || this.isSaving()) return;
    if (mode === 'register' ? !empNo.trim() || !name.trim() : !userId) {
      this.modalError.show(mode === 'register' ? 'Enter the employee number and full name.' : 'Select a user.');
      return;
    }
    if (!/^(?=.*[A-Za-z])(?=.*\d).{8,}$/.test(password.trim()) || password !== confirmPassword) {
      this.modalError.show('Enter matching passwords of at least 8 characters with a letter and a number.');
      return;
    }
    if (!await this.dialog.confirmChange(mode === 'register' ? 'save' : 'update', mode === 'register' ? 'Create this user account?' : 'Reset the password for this user?')) return;
    this.isSaving.set(true);
    this.modalError.clear();
    const operation = mode === 'register'
      ? this.authService.register({ empNo, userId, name, email: email || undefined, mobile: mobile || undefined, password })
      : this.authService.resetPassword(userId, password);
    operation.subscribe({
      next: result => {
        this.isSaving.set(false);
        this.closeAccountDialog();
        this.successToast.show(result.message || (mode === 'register' ? 'User account created.' : 'Password reset.'));
        this.loadAllRoles();
      },
      error: err => {
        this.isSaving.set(false);
        this.modalError.show(err.error?.message || 'Could not save the user account.');
      }
    });
  }

  loadAllRoles(): void {
    this.isLoadingList.set(true);
    this.apiService.getAllUserRoles().subscribe({
      next: (users) => {
        this.allUsers.set(users);
        this.isLoadingList.set(false);
      },
      error: () => {
        this.isLoadingList.set(false);
      }
    });
  }

  clearFilters(): void {
    this.searchFilter.set('');
    this.deptFilter.set('ALL');
    this.roleFilter.set('ALL');
  }

  openAssignModal(): void {
    this.isEditFromRow.set(false);
    this.modalError.clear();
    const first = this.allUsers()[0] || null;
    if (first) {
      this.searchEmpNo.set(first.empNo);
      this.selectedUser.set(first);
      this.selectedRole.set(first.role || 1);
    } else {
      this.searchEmpNo.set('');
      this.selectedUser.set(null);
      this.selectedRole.set(1);
    }
    this.showModal.set(true);
  }

  openEditModal(user: UserRoleItem): void {
    this.isEditFromRow.set(true);
    this.modalError.clear();
    this.searchEmpNo.set(user.empNo);
    this.selectedUser.set(user);
    this.selectedRole.set(user.role || 1);
    this.showModal.set(true);
  }

  closeModal(): void {
    this.showModal.set(false);
    this.modalError.clear();
  }

  onModalEmployeeSelect(empNo: string): void {
    this.searchEmpNo.set(empNo);
    this.modalError.clear();
    const found = this.allUsers().find(u => String(u.empNo) === String(empNo));
    if (found) {
      this.selectedUser.set(found);
      this.selectedRole.set(found.role || 1);
    } else if (empNo) {
      this.validateUser();
    }
  }

  validateUser(): void {
    const empNo = String(this.searchEmpNo() ?? '').trim();
    this.modalError.clear();

    if (!empNo) {
      this.modalError.show('Please enter or select an Employee No.');
      return;
    }

    this.isValidating.set(true);
    this.apiService.getUserRoleDetails(empNo).subscribe({
      next: (details) => {
        this.selectedUser.set(details);
        this.selectedRole.set(details.role || 1);
        this.isValidating.set(false);
      },
      error: (err) => {
        this.selectedUser.set(null);
        this.isValidating.set(false);
        const msg = err.error?.message || 'User account does not exist';
        this.modalError.show(msg);
      }
    });
  }

  async saveUserRole(): Promise<void> {
    const user = this.selectedUser();
    if (!user) {
      this.modalError.show('Please select an employee first.');
      return;
    }

    const role = this.selectedRole();
    if (!role) {
      this.modalError.show('Please select a role.');
      return;
    }

    if (!await this.dialog.confirmChange('update', 'Apply this role to the selected user?')) return;
    this.isSaving.set(true);
    this.modalError.clear();

    this.apiService.assignUserRole(user.empNo, role).subscribe({
      next: (res) => {
        this.isSaving.set(false);
        this.closeModal();
        this.successToast.show(res.message || this.language.message("Role updated for {0} (#{1}).", user.empName, user.empNo));


        this.loadAllRoles();

        const currentUser = this.authService.currentUser();
        if (currentUser && (currentUser.empNo === user.empNo || currentUser.userId === user.userId)) {
          this.authService.refreshSession();
        }
      },
      error: (err) => {
        this.isSaving.set(false);
        this.modalError.show(err.error?.message || 'Failed to update user role.');
      }
    });
  }
}
