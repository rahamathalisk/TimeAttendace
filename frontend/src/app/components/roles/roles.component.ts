import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { Component, OnInit, signal, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { UserRoleItem } from '../../core/models/models';

@Component({
  selector: 'app-roles',
  standalone: true,
  imports: [CommonModule, FormsModule, DdMmYyyyPipe],
  templateUrl: './roles.component.html',
  styleUrls: ['./roles.component.scss']
})
export class RolesComponent implements OnInit {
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
  errorMessage = signal<string>('');
  successMessage = signal<string>('');
  modalError = signal<string>('');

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
    public authService: AuthService
  ) {}

  ngOnInit(): void {
    this.loadAllRoles();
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
    this.modalError.set('');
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
    this.modalError.set('');
    this.searchEmpNo.set(user.empNo);
    this.selectedUser.set(user);
    this.selectedRole.set(user.role || 1);
    this.showModal.set(true);
  }

  closeModal(): void {
    this.showModal.set(false);
    this.modalError.set('');
  }

  onModalEmployeeSelect(empNo: string): void {
    this.searchEmpNo.set(empNo);
    this.modalError.set('');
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
    this.modalError.set('');

    if (!empNo) {
      this.modalError.set('Please enter or select an Employee No.');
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
        this.modalError.set(msg);
      }
    });
  }

  saveUserRole(): void {
    const user = this.selectedUser();
    if (!user) {
      this.modalError.set('Please select an employee first.');
      return;
    }

    const role = this.selectedRole();
    if (!role) {
      this.modalError.set('Please select a role.');
      return;
    }

    this.isSaving.set(true);
    this.modalError.set('');
    this.errorMessage.set('');
    this.successMessage.set('');

    this.apiService.assignUserRole(user.empNo, role).subscribe({
      next: (res) => {
        this.isSaving.set(false);
        this.closeModal();
        this.successMessage.set(res.message || `Role updated for ${user.empName} (#${user.empNo}).`);
        setTimeout(() => this.successMessage.set(''), 4000);

        this.loadAllRoles();

        const currentUser = this.authService.currentUser();
        if (currentUser && (currentUser.empNo === user.empNo || currentUser.userId === user.userId)) {
          this.authService.refreshSession();
        }
      },
      error: (err) => {
        this.isSaving.set(false);
        this.modalError.set(err.error?.message || 'Failed to update user role.');
      }
    });
  }
}
