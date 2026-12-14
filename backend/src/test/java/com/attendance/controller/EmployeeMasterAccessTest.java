package com.attendance.controller;

import com.attendance.entity.TAEmployee;
import com.attendance.security.UserPrincipal;
import com.attendance.service.MasterService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.MockMakers.SUBCLASS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.withSettings;

class EmployeeMasterAccessTest {
    private final MasterController controller = new MasterController();
    private final MasterService service = mock(MasterService.class, withSettings().mockMaker(SUBCLASS));
    private final UserPrincipal admin = new UserPrincipal("admin", null, "Admin", null, 2, "A");

    EmployeeMasterAccessTest() {
        ReflectionTestUtils.setField(controller, "masterService", service);
    }

    @Test
    void readOnlyModeBlocksEmployeeWritesEvenForAdministrators() {
        ReflectionTestUtils.setField(controller, "legacyReadOnly", true);

        assertEquals(false, controller.employeeMasterCapabilities().get("employeeMasterChanges"));
        assertEquals(403, controller.saveEmployee(new TAEmployee(), admin).getStatusCode().value());
        assertEquals(403, controller.deleteEmployee("101", admin).getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test
    void sharedPortalWithMasterGrantsAllowsAdministratorChanges() {
        ReflectionTestUtils.setField(controller, "legacyReadOnly", true);
        ReflectionTestUtils.setField(controller, "sharedEmployeeChanges", true);
        assertEquals(true, controller.employeeMasterCapabilities().get("employeeMasterChanges"));
        assertEquals(200, controller.deleteEmployee("101", admin).getStatusCode().value());
        verify(service).deleteEmployee("101");
    }

    @Test
    void standaloneModeAllowsAdministratorEmployeeWrites() {
        TAEmployee employee = new TAEmployee();

        assertEquals(true, controller.employeeMasterCapabilities().get("employeeMasterChanges"));
        assertEquals(200, controller.saveEmployee(employee, admin).getStatusCode().value());
        assertEquals(200, controller.deleteEmployee("101", admin).getStatusCode().value());
        verify(service).saveEmployee(employee);
        verify(service).deleteEmployee("101");
    }
}
