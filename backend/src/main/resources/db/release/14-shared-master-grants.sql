-- Apply only to an existing shared-tadb portal account after rehearsing on a database copy.
GRANT INSERT, UPDATE ON tadb.ta_employee TO 'ta_mobile_portal'@'localhost';
GRANT INSERT, UPDATE, DELETE ON tadb.ta_company TO 'ta_mobile_portal'@'localhost';
GRANT INSERT, UPDATE, DELETE ON tadb.ta_department TO 'ta_mobile_portal'@'localhost';
GRANT INSERT, UPDATE, DELETE ON tadb.ta_location TO 'ta_mobile_portal'@'localhost';
GRANT INSERT, UPDATE, DELETE ON tadb.ta_deptlocation TO 'ta_mobile_portal'@'localhost';
GRANT INSERT, UPDATE, DELETE ON tadb.ta_shift TO 'ta_mobile_portal'@'localhost';
GRANT INSERT, UPDATE, DELETE ON tadb.ta_paramtr TO 'ta_mobile_portal'@'localhost';
GRANT INSERT, UPDATE, DELETE ON tadb.ta_office_loc_pins TO 'ta_mobile_portal'@'localhost';
GRANT INSERT ON tadb.ta_shift_log TO 'ta_mobile_portal'@'localhost';
