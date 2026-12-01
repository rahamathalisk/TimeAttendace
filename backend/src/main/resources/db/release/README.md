# TimeAttendace database release

The source dump reports MySQL 8.0.43. The release was exercised against a local MySQL 8.4.13 restore. Rehearse on staging with the production server version and service account before the cutover. Use the scripts with the target schema selected. The supplied production dump is test input and is never part of the release.

## Apply the release

1. Take a restorable backup with routines and views. Pause writes and scheduled jobs during the cutover to keep the backup and release checks comparable.
2. Check the target database name and run these read-only queries. Investigate any duplicate or null GPS pin IDs before running the migration. Investigate duplicate attendance summaries before recalculating the affected dates.

   ```sql
   SELECT DATABASE(), VERSION(), @@lower_case_table_names;
   SELECT ID, COUNT(*) FROM ta_office_loc_pins
   GROUP BY ID HAVING ID IS NULL OR COUNT(*) > 1;
   SELECT EmpSeq, TrntDate, COUNT(*) FROM ta_time_attend_summry
   GROUP BY EmpSeq, TrntDate HAVING COUNT(*) > 1;
   SELECT ROUTINE_NAME, SECURITY_TYPE FROM information_schema.routines
   WHERE ROUTINE_SCHEMA = DATABASE()
     AND ROUTINE_NAME IN ('tap_attendsummry1', 'tap_attendsummry2', 'tap_attendsummry1_release');
   ```

3. Run [01-schema-and-leave.sql](01-schema-and-leave.sql) with a database migration account and stop on the first error. MySQL DDL commits separately. Re-run the script after resolving an error. It creates the five leave tables, adds three nullable fields to legacy tables, gives the GPS pin ID a primary key and auto-increment, and widens the legacy shift work-hours field while preserving its nullability and default. It leaves existing leave catalog entries in place. Confirm the seeded Annual Leave and Unpaid Leave settings against your approved leave policy before opening enrollment.
4. The dump already contains both legacy routines. Use [02-restore-missing-attendance-routines.sql](02-restore-missing-attendance-routines.sql) only if the target is missing either one. It creates missing routines as the executing owner, and existing routine definitions remain available. MySQL 8.0.29 or newer is required for this script and the next one.
5. Run [03-attendance-release-routine.sql](03-attendance-release-routine.sql) to install the split-shift fix alongside the legacy routines. Grant the backend account `EXECUTE` on `tap_attendsummry1_release`, `CREATE TEMPORARY TABLES` on the schema, `SELECT` and `UPDATE` on the single-row release lock, and the read and write permissions used by the routine. It runs as the caller. Keep normal application permissions for the five leave tables. Verify grants with the actual backend account.
6. Deploy the updated app with `ATTENDANCE_CALCULATION_PROCEDURE=tap_attendsummry1_release`. The app starts with Hibernate DDL disabled and performs no startup schema alterations or bulk account provisioning. Automatic leave accrual is disabled until configured. Run and verify a manual accrual before enabling `LEAVE_ACCRUAL_MONTHLY_CRON` or `LEAVE_ACCRUAL_DAILY_CRON` if your rollout needs them. Both schedules use Asia/Kuwait.

## Verify and roll back

- Confirm the five leave tables, both seeded leave codes, and the three attendance routines. Compare row counts and checksums for pre-existing columns against the backup before enabling writes. Use a fixture account on staging to exercise the leave request, approval, resumption, accrual, and cancellation flows.
- Test daily processing on a staging date with known punches. Check the first and second punch pairs, paid and unpaid leave reports, permission and outside-duty minutes, and repeat processing. The release routine updates calculated fields for the selected date and preserves the summary ID, creation metadata, and legacy leave fields on existing rows. It attributes punches by transaction date. Cross-midnight attendance and any payroll-specific overtime rules require separate acceptance tests.
- Do not run historical recalculation as part of the deployment. Coordinate with any external scheduler calling the original procedure, which uses its own transaction behavior and does not participate in the app routine's lock.
- For an application rollback, redeploy the previous app and restore its attendance configuration. Leave the additive tables and columns in place to retain data collected after cutover. For a data rollback, use the verified backup with a plan to preserve post-cutover writes.
