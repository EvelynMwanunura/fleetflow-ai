package com.fleetflow.backend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class VehicleControllerTest {

    private VehicleService vehicleService;
    private MockMvc mockMvc;
    private LocalValidatorFactoryBean validator;

    @BeforeEach
    void setUp() {
        vehicleService = mock(VehicleService.class);
        validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = standaloneSetup(new VehicleController(vehicleService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @AfterEach
    void tearDown() {
        validator.destroy();
    }

    @Test
    void createVehicleReturnsCreatedForValidRequest() throws Exception {
        when(vehicleService.createVehicle(
                any(Vehicle.class),
                isNull()))
                .thenAnswer(invocation -> {
                    Vehicle vehicle = invocation.getArgument(0);
                    vehicle.setVersion(0L);
                    return vehicle;
                });

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validVehicleJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void updateVehicleReturnsUpdatedVehicleWithNextVersion() throws Exception {
        when(vehicleService.updateVehicle(
                eq(1L),
                any(Vehicle.class),
                isNull()))
                .thenAnswer(invocation -> {
                    Vehicle vehicle = invocation.getArgument(1);
                    vehicle.setVersion(1L);
                    return vehicle;
                });

        mockMvc.perform(put("/api/v1/vehicles/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validVehicleJsonWithVersion(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void updateVehicleReturnsConflictForStaleVersion() throws Exception {
        when(vehicleService.updateVehicle(
                eq(1L),
                any(Vehicle.class),
                isNull()))
                .thenThrow(new StaleVehicleException(1L));

        mockMvc.perform(put("/api/v1/vehicles/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validVehicleJsonWithVersion(0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    @Test
    void updateVehicleReturnsBadRequestWhenVersionIsMissing() throws Exception {
        when(vehicleService.updateVehicle(
                eq(1L),
                argThat(vehicle -> vehicle.getVersion() == null),
                isNull()))
                .thenThrow(new VehicleVersionRequiredException());

        mockMvc.perform(put("/api/v1/vehicles/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validVehicleJson()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.fieldErrors.version[0]")
                        .value("must not be null"));
    }

    @Test
    void createVehicleReturnsBadRequestWithFieldMessagesForInvalidRequest()
            throws Exception {
        String invalidVehicle = validVehicleJson()
                .replace("\"vehicleType\": \"VAN\"", "\"vehicleType\": \"Truck\"");

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidVehicle))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("\"error\":\"Bad Request\"")))
                .andExpect(content().string(containsString("\"message\":\"Validation failed\"")))
                .andExpect(content().string(containsString("\"vehicleType\"")));
    }

    @Test
    void getMissingVehicleReturnsNotFoundWithExistingErrorFormat()
            throws Exception {
        when(vehicleService.getVehicleById(99L, null))
                .thenThrow(new VehicleNotFoundException(99L));

        mockMvc.perform(get("/api/v1/vehicles/99"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("\"error\":\"Not Found\"")))
                .andExpect(content().string(containsString(
                        "\"message\":\"Vehicle not found with ID: 99\"")));
    }

    @Test
    void createDuplicateVehicleReturnsConflictWithExistingErrorFormat()
            throws Exception {
        when(vehicleService.createVehicle(
                any(Vehicle.class),
                isNull()))
                .thenThrow(new DuplicateVehicleException("REG-001"));

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validVehicleJson()))
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("\"error\":\"Conflict\"")))
                .andExpect(content().string(containsString(
                        "\"message\":\"A vehicle with registration number REG-001 already exists.\"")));
    }

    @Test
    void deleteVehicleReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/v1/vehicles/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteVehicleReturnsConflictWhenHistoricalRecordsExist()
            throws Exception {
        org.mockito.Mockito.doThrow(new ResourceConflictException(
                        "Vehicle has operational or financial records and cannot be deleted. "
                                + "Set its status to INACTIVE instead."))
                .when(vehicleService)
                .deleteVehicle(1L, null);

        mockMvc.perform(delete("/api/v1/vehicles/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(
                        "Vehicle has operational or financial records and cannot be deleted. "
                                + "Set its status to INACTIVE instead."));
    }

    private static String validVehicleJson() {
        return """
                {
                  "registrationNumber": "REG-001",
                  "make": "FleetFlow",
                  "model": "Transit",
                  "yearOfManufacture": 2024,
                  "vehicleType": "VAN",
                  "capacity": null,
                  "currentMileage": null,
                  "status": "AVAILABLE"
                }
                """;
    }

    private static String validVehicleJsonWithVersion(long version) {
        return validVehicleJson().replace(
                "\"registrationNumber\":",
                "\"version\": " + version + ",\n  \"registrationNumber\":");
    }
}
