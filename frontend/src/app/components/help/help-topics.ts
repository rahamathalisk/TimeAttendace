type Access = 'all' | 'supervisory' | 'admin';

export interface HelpTopic {
  title: string;
  menu: string;
  route?: string;
  params?: Record<string, string>;
  access?: Access;
  steps: string[];
  note?: string;
}

export interface HelpSection {
  id: string;
  title: string;
  topics: HelpTopic[];
}

function master(title: string, tab: string, steps: string[], note?: string): HelpTopic {
  return { title, menu: 'Master Setup', route: '/masters', params: { tab }, access: 'admin', steps, note };
}

export const HELP_SECTIONS: HelpSection[] = [
  {
    id: 'account', title: 'Account', topics: [
      {
        title: 'Sign in and sign out', menu: 'Sign In / Account menu',
        steps: [
          'Enter your User ID or Employee No and password on the sign-in screen. Select Sign In.',
          'If you cannot sign in, check the account ID and ask your administrator to reset the password if needed.',
          'Open the account menu in the top right and select Logout when you are done.'
        ]
      },
      {
        title: 'My Profile', menu: 'Account menu → My Profile', route: '/profile',
        steps: [
          'Update your display name, email address or mobile number. Enter the mobile number with digits only and no leading zero.',
          'Select Upload photo or Change photo and choose a JPG or PNG up to 2 MB. To clear the photo, select Remove photo.',
          'Select Save changes. The saved name and photo appear in the account menu. Select Discard changes to restore the last saved details.'
        ],
        note: 'User ID, employee number and role are managed separately. The profile photo is separate from the Employee Master photo.'
      },
      {
        title: 'Change password', menu: 'Account menu → Change password', route: '/profile/password',
        steps: [
          'Enter your current password, then enter a different new password of at least six characters.',
          'Enter the new password again and select Change password.',
          'Sign in with the new password. The change ends your existing sessions.'
        ]
      }
    ]
  },
  {
    id: 'leave', title: 'Leave', topics: [
      {
        title: 'Apply Leave', menu: 'Leave Administration → Apply Leave', route: '/leave', params: { tab: 'apply' },
        steps: [
          'Choose the employee if the selector is available, then choose the leave type and the from and to dates.',
          'Enter the reason and optionally an emergency contact phone. Review the requested days and the Live Balance Check.',
          'Select Submit Application. Review the status in Apply Leave Resumption or the application history under Leave Tracking & Balances.'
        ],
        note: 'Fridays are reserved until final return approval. Registered holidays are excluded. Returning on the expected working day does not add a weekend charge.'
      },
      {
        title: 'Leave Tracking & Balances', menu: 'Leave Administration → Leave Tracking & Balances',
        route: '/leave', params: { tab: 'balance' },
        steps: [
          'Select the employee if the selector is available. Set Balance year and leave the field to refresh the balances.',
          'Review days available, Opening, Entitled, Accrued, Used and Pending for each leave type. For Annual Leave, also review the last accrual month and days above the cap.',
          'Scroll the accrual log and application history to see previous entries and their status.'
        ]
      },
      {
        title: 'Approval Reminders & Delegation', menu: 'Leave Administration → Approval Reminders & Delegation', route: '/approval-cover', access: 'admin',
        steps: [
          'Search assigned requests by employee or approver. Choose Overdue for levels waiting 24 hours or longer.',
          'Select Remind and confirm to add an inbox and dashboard reminder. No email is sent.',
          'Select Delegate, choose a substitute outside the approval chain, set the Kuwait dates and enter a reason. Confirm the change. Use Revoke to return the task early.'
        ]
      },
      {
        title: 'Employee Leave Statement', menu: 'Leave Administration → Employee Leave Statement', route: '/leave-statement',
        steps: [
          'Choose a year and refresh. Administrators can also select another employee.',
          'Choose a leave type. Follow each net change to the running balance. Select a document number to view the request.',
          'Export the selected statement as CSV. Reconstructed entries may lack exact times.'
        ]
      },
      {
        title: 'Team Leave Calendar', menu: 'Leave Administration → Team Leave Calendar', route: '/team-calendar',
        steps: [
          'Choose a month and select a day to see approved absences and the lowest available headcount.',
          'Administrators can select a department, change its minimum staff and confirm Save. Zero disables low staffing warnings.',
          'Overlap and minimum staffing notices help reviewers plan coverage. They do not block approval.'
        ]
      },
      {
        title: 'Accrual Monitoring', menu: 'Leave Administration → Accrual Monitoring', route: '/accrual-monitor', access: 'admin',
        steps: [
          'Choose a month. Check the latest attempts, missing credits and amounts above the cap.',
          'Verify that opening balances do not already include the selected month. Search and filter to inspect individual estimates.',
          'Select Post all outstanding and confirm. The entire outstanding group is processed even when filtered. Refresh to verify the run.'
        ]
      },
      {
        title: 'Year-End Leave Review', menu: 'Leave Administration → Year-End Leave Review',
        route: '/year-end-leave', access: 'admin',
        steps: [
          'Choose a closing year and select Refresh. Search by employee name or number and compare annual closing days with the next opening.',
          'Check pending days, returns and held Fridays. Review missing and protected openings without changing them.',
          'For completed years, select Ready to review. Check the difference, choose Approve difference and enter a reason. Verify the adjustment in the accrual log and Audit Logs.'
        ]
      },
      {
        title: 'Enter opening leave balances', menu: 'Leave Administration → Update Initial Leave',
        route: '/leave', params: { tab: 'balance' }, access: 'admin',
        steps: [
          'Choose a cutover date and collect each employee’s closing balance by leave type. Record the last month already accrued in the old system.',
          'In Leave Tracking & Balances, select the employee and year, then choose Set up or adjust balance and Initial Employee Leave Setup.',
          'Changing the employee, type or year reloads the saved amounts. For annual leave, enter the opening balance and any accrued and used days separately. For other types, enter used days against the yearly allowance.',
          'Enter the cutover date in Remarks, check the usable-balance preview, and select Save Initial / Updated Leave. Check the saved balance and the INITIAL_SETUP entry in the log. Repeat for each employee and leave type.',
          'For a later correction, choose Manual Leave Balance Adjustment, review all values before saving and record the reason in Remarks.'
        ],
        note: 'System openings follow prior-year changes. For an imported or manual opening, compare the previous closing balance before choosing Use as opening balance. Review the difference before saving.'
      },
      {
        title: 'Run Monthly Leave Accrual', menu: 'Leave Administration → Run Monthly Leave Accrual',
        route: '/leave', params: { tab: 'balance' }, access: 'admin',
        steps: [
          'Confirm the current month is the next month due. Start regular accrual with the first month excluded from the old system closing balance.',
          'Select the current or missed accrual month and choose Preview accrual. Review the employees before posting.',
          'If you repeat the run for the same month, employees already credited for that month are skipped. Review the result for employees who were newly credited.'
        ],
        note: 'Initial setup does not mark a month as accrued. Administrators can change the monthly rate and see the last and next automatic runs on the balance page. Previously posted credits retain their original amounts.'
      },
      {
        title: 'Return to duty and print a leave slip', menu: 'Leave Administration → Apply Leave Resumption',
        route: '/leave', params: { tab: 'history' },
        steps: [
          'Find the approved leave application. Select PDF Slip to download the official leave slip.',
          'Select Resume Duty on or after your return. Enter the actual date and remarks. Future returns cannot be approved.',
          'Select Submit Resumption for Approval. Check the application history for the resumption decision.'
        ]
      },
      {
        title: 'Approval Inbox', menu: 'Leave Administration → Approval Inbox (Leave and Resumptions)',
        route: '/leave', params: { tab: 'approve' }, access: 'supervisory',
        steps: [
          'Review Pending Leave Requests. Confirm the employee, dates, charged days, reason and workflow level before choosing Approve or Reject.',
          'Enter the comments requested when rejecting. When the workflow has another level, approval forwards the request to that level.',
          'Review Pending Duty Resumptions. Compare the reported return date with the approved leave, then approve or reject the resumption.'
        ]
      },
      {
        title: 'Leave Approval Hierarchy', menu: 'Master Setup → Leave Approval Hierarchy',
        route: '/leave-workflow', access: 'admin',
        steps: [
          'Search by employee name or number, then select the employee to load their current workflow.',
          'Select Add approval level and choose an approver. Repeat for each level. Use the up and down arrows to set the sequence and the trash icon to remove a level.',
          'Select Save hierarchy and verify the order for that employee. Select Discard changes to restore the saved order.'
        ],
        note: 'New leave and return-to-duty requests use the saved order. With no levels configured, requests go to the administrator approval inbox.'
      }
    ]
  },
  {
    id: 'attendance', title: 'Attendance and reports', topics: [
      {
        title: 'Executive Attendance Dashboard', menu: 'Dashboard', route: '/dashboard', access: 'supervisory',
        steps: [
          'Choose a date in Department Live Attendance Status or select Today.',
          'Review total workforce, present, approved leave and absent counts. Compare department attendance progress.',
          'Select Refresh Metrics to reload the selected date.'
        ]
      },
      {
        title: 'Monthly Attendance Sign-off', menu: 'Time Attendance → Monthly Attendance Sign-off', route: '/month-signoff', access: 'admin',
        steps: [
          'Choose a completed month. Review all exceptions, open affected dates and resolve pending corrections.',
          'Confirm the review, enter a reason and sign off the entire month. Download Excel with the signed reference.',
          'If attendance changes, reopen the month with a reason. Review it again and issue a new reference.'
        ]
      },
      {
        title: 'Attendance Exceptions', menu: 'Time Attendance → Attendance Exceptions',
        route: '/attendance-exceptions', access: 'supervisory',
        steps: [
          'Set the dates and select Refresh. Filter by employee or exception type. A day can have several flags.',
          'Choose View day to see the original report. Choose Review request to open a pending correction for a decision.'
        ]
      },
      {
        title: 'Reports & Attendance Enquiry', menu: 'Time Attendance → Reports & Attendance Enquiry / My Attendance Enquiry',
        route: '/reports',
        steps: [
          'Set the From Date and To Date. If available, filter by department, location, level or employee.',
          'Choose Detail Report for daily attendance or Shortage Report for shortages and recorded outages. Choose IN / OUT, Official / Outside Duties or Permissions to see those transaction records.',
          'Select Filter Records. Review the daily rows and totals. Shortage is shown in hours and minutes.',
          'Select an employee tab. Check the employee number and dates before exporting. Choose All matching employees to include everyone in the results.',
          'Download PDF includes attendance detail and shortage in one bilingual report. Select Export Excel for the selected report type when it is available for your role.'
        ],
        note: 'Breaks between OUT and IN are excluded. Approved permission and outside duty offset shortage, even outside shift hours. OUT grace waives eligible early departure minutes without increasing attended time.'
      },
      {
        title: 'Attendance Adjustments', menu: 'Time Attendance → Adjustments (Missed IN/OUT)',
        route: '/attendance', params: { view: 'adjustments' }, access: 'admin',
        steps: [
          'Select the employee and choose Missed IN, Missed OUT, Permission or Out Duty.',
          'Enter the entry date and punch time, or the from and to times for a permission or out-duty entry. Review the duration and add the location and reason as applicable.',
          'Select Submit Entry. Check the Recent Adjustment Log and use Delete Adjustment on the correct row if an entry must be removed.'
        ]
      },
      {
        title: 'Attendance Outages', menu: 'Time Attendance → Attendance Outages',
        route: '/attendance-outages', access: 'admin',
        steps: [
          'Choose the outage date and cause. Select all employees or one affected employee.',
          'Enter the remarks to display in the attendance report, then select Save outage.',
          'Run the TA report for that date. Check the outage cause, remarks and zero shortage for affected employees.',
          'Use the edit or remove action in Recorded outages to correct an incident. Review the change in Audit Logs.'
        ]
      },
      {
        title: 'Registered Mobile Devices', menu: 'Time Attendance → Registered Devices',
        route: '/attendance', params: { view: 'devices' }, access: 'admin',
        steps: [
          'Enter the employee number and select Search.',
          'Check the employee and device information. Enter a reason for the reset or deletion.',
          'Choose the reset or delete action on the intended row, review the confirmation and check the resulting list.'
        ],
        note: 'Reset unlocks or deactivates the device registration. Delete removes the mobile registration for the selected employee.'
      }
    ]
  },
  {
    id: 'masters', title: 'Master Setup', topics: [
      master('Employees', 'employees', [
        'Search or filter the Employees list. Select Add Entry for a new employee, or Update employee on the matching row.',
        'Enter the employee number and name, then review company, department, location, designation, shift group, personal details and status. Fill all required fields.',
        'To add a master photo, choose a JPG or PNG up to 65,535 bytes. Use the photo remove button if needed, then save.',
        'Verify the saved row. Use Delete Employee on the intended row only when the employee record should be removed.'
      ]),
      master('Departments', 'departments', [
        'Select Add Entry or Edit Department on an existing row.',
        'Enter the department name and Arabic name if applicable, then save and verify the row.',
        'Use Delete Department on the intended row if it should be removed.'
      ]),
      master('Company', 'companies', [
        'Select Add Entry or Edit Company on an existing row.',
        'Enter the company name, choose its status and save.',
        'Verify the list. Use Delete Company on the intended row if it should be removed.'
      ]),
      master('Locations', 'locations', [
        'Select Add Entry or Edit Location on an existing row.',
        'Enter the location name, latitude, longitude, radius in meters and status. Save the record.',
        'Verify the list. Use Delete Location on the intended row if it should be removed.'
      ], 'The radius is stored as location configuration. Attendance reports show the location saved with the punch or use the Location Master name if needed.'),
      master('Department Locations', 'dept-locations', [
        'Select Add Entry or Edit Mapping. Choose the department and location to link.',
        'Set the status, save and verify the relationship.',
        'Use Delete Mapping to remove the intended department and location link.'
      ]),
      master('Shifts', 'shifts', [
        'Select Add Entry or Edit Shift on the intended row.',
        'Choose the employee, shift group and effective date. Set both times for each shift and review IN and OUT grace minutes.',
        'Save and check the assigned shift in the list. Use Delete Shift on the intended row if needed.'
      ]),
      master('Parameters', 'parameters', [
        'Select Add Entry or Edit Parameter. Choose a record type, then enter the parameter code and long description. Use Manage Parameter Types to add or rename categories.',
        'Review the short description, status and applicable string, number or time fields for that parameter.',
        'Save and verify the row. Use Delete Parameter on the intended row if it should be removed.'
      ]),
      {
        title: 'Holiday Master', menu: 'Master Setup → Holiday Master', route: '/holiday-master', access: 'admin',
        steps: [
          'Enter the holiday date, name and optional notes. Select Save Holiday.',
          'Check Registered Holidays. Select Edit to correct an entry, or Remove and confirm to remove it.',
          'Verify the date in the attendance report and the leave calculation.'
        ],
        note: 'Registered holidays appear in attendance reporting and are excluded from leave deductions.'
      },
      {
        title: 'Bulk Setup', menu: 'Master Setup → Bulk Setup', route: '/bulk-setup', access: 'admin',
        steps: [
          'Choose opening balances, shifts or approval hierarchy. Download the matching Excel template.',
          'Use one row per employee. Upload the workbook and preview all rows. Correct any errors and preview again.',
          'Check before and after values, confirm Import all rows and verify the result in Audit Logs.'
        ]
      },
      {
        title: 'Audit Logs', menu: 'Master Setup → Audit Logs', route: '/audit-logs', access: 'admin',
        steps: [
          'Enter an employee number to look up their changes. Optionally set the date range, change type or action and select Apply filters.',
          'Check the Changed by and Date and time columns. Select View to see the stored values before and after the change and any captured reason.',
          'Use Previous and Next to browse results, or Clear to reset the filters.'
        ],
        note: 'Dates and times use Kuwait time. Leave the employee filter blank to include changes to records such as holidays and locations.'
      }
    ]
  },
  {
    id: 'users', title: 'User Management', topics: [
      {
        title: 'Register New User', menu: 'User Management → Register New User', route: '/users', access: 'admin',
        steps: [
          'Open Register New User and enter the employee number. Check any employee details the form loads.',
          'Complete the User ID, full name and any contact details. Enter and confirm the initial password, then save.',
          'Find the account in User Management and use Assign Role if its access needs to change.'
        ]
      },
      {
        title: 'Change / Reset Password for a user', menu: 'User Management → Change / Reset Password',
        route: '/users', access: 'admin',
        steps: [
          'Choose Change / Reset Password and select the intended user, or use the password action on that user’s row.',
          'Enter and confirm the new password, then save and communicate the new password through your approved internal process.',
          'The reset ends the user’s existing sessions. The user then signs in with the new password.'
        ]
      },
      {
        title: 'Assign or edit a role', menu: 'User Management → Assign Role', route: '/users', access: 'admin',
        steps: [
          'Find the account using the search, department and role filters. Use Reset Filters to clear the filters.',
          'Select Assign Role and choose the employee, or select the edit role action on an existing row.',
          'Choose User, Manager or Admin. Save the role and verify it in the list.'
        ]
      }
    ]
  }
];
