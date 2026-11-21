package lt.vu.serviceflow.requests;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import lt.vu.serviceflow.catalog.ServiceType;
import lt.vu.serviceflow.catalog.ServiceTypeRepository;
import lt.vu.serviceflow.common.BadRequestException;
import lt.vu.serviceflow.common.ConflictException;
import lt.vu.serviceflow.common.NotFoundException;
import lt.vu.serviceflow.customers.CustomerService;
import lt.vu.serviceflow.notifications.NotificationTexts.Cause;
import lt.vu.serviceflow.notifications.NotificationService;
import lt.vu.serviceflow.scheduling.Appointment;
import lt.vu.serviceflow.scheduling.AppointmentRepository;
import lt.vu.serviceflow.scheduling.AppointmentStatus;
import lt.vu.serviceflow.users.UserRepository;
import lt.vu.serviceflow.workorders.WorkOrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-10T08:00:00Z");
    private static final Actor CUSTOMER = new Actor(5L, false);
    private static final Actor OTHER_CUSTOMER = new Actor(6L, false);
    private static final Actor DISPATCHER = new Actor(9L, true);

    @Mock ServiceRequestRepository requests;
    @Mock RequestStatusHistoryRepository history;
    @Mock ServiceTypeRepository serviceTypes;
    @Mock CustomerService customers;
    @Mock UserRepository users;
    @Mock AppointmentRepository appointments;
    @Mock WorkOrderService workOrders;
    @Mock NotificationService notifications;

    private RequestService service() {
        return new RequestService(requests, history, serviceTypes, customers, users, appointments, workOrders,
                notifications, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static ServiceType serviceType(boolean active) {
        ServiceType st = new ServiceType();
        st.update("AC_REPAIR", "Air conditioner repair", null, 120, 4, 24, active, Set.of());
        ReflectionTestUtils.setField(st, "id", 10L);
        return st;
    }

    private static CreateRequestRequest createRequest(Instant from, Instant to, Long equipmentId) {
        return new CreateRequestRequest(10L, equipmentId, "  Noisy unit ", "Tilzes 1", "Siauliai",
                55.93, 23.31, from, to, Urgency.URGENT);
    }

    private static ServiceRequest existingRequest(long id, long customerId) {
        ServiceRequest r = new ServiceRequest(customerId, serviceType(true), null, null, "Tilzes 1", "Siauliai",
                55.93, 23.31, null, null, Urgency.NORMAL, 4, NOW.plus(Duration.ofHours(24)), NOW);
        ReflectionTestUtils.setField(r, "id", id);
        return r;
    }

    // ---- creating

    @Test
    void createComputesPriorityAndDeadlineAndRecordsHistory() {
        when(serviceTypes.findById(10L)).thenReturn(Optional.of(serviceType(true)));
        when(requests.save(any(ServiceRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        ServiceRequestDto dto = service().create(CUSTOMER, createRequest(null, null, null));

        assertThat(dto.status()).isEqualTo(RequestStatus.NEW);
        assertThat(dto.priorityWeight()).isEqualTo(12);                       // 4 x 3 (urgent)
        assertThat(dto.slaDeadline()).isEqualTo(NOW.plus(Duration.ofHours(12))); // 24 h x 0.5
        assertThat(dto.description()).isEqualTo("Noisy unit");
        verify(customers).ensureProfile(5L);
        ArgumentCaptor<RequestStatusHistory> saved = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(saved.capture());
        assertThat(saved.getValue().getFromStatus()).isNull();
        assertThat(saved.getValue().getToStatus()).isEqualTo(RequestStatus.NEW);
        assertThat(saved.getValue().getChangedBy()).isEqualTo(5L);
    }

    @Test
    void createRejectsServiceThatIsNotAvailable() {
        when(serviceTypes.findById(10L)).thenReturn(Optional.of(serviceType(false)));

        assertThatThrownBy(() -> service().create(CUSTOMER, createRequest(null, null, null)))
                .isInstanceOf(BadRequestException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void createRejectsTimeWindowInThePast() {
        assertThatThrownBy(() -> service().create(CUSTOMER,
                createRequest(NOW.minusSeconds(7200), NOW.minusSeconds(60), null)))
                .isInstanceOf(BadRequestException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void createRejectsTimeWindowThatEndsBeforeItStarts() {
        assertThatThrownBy(() -> service().create(CUSTOMER,
                createRequest(NOW.plusSeconds(7200), NOW.plusSeconds(3600), null)))
                .isInstanceOf(BadRequestException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void createRejectsEquipmentOfAnotherCustomer() {
        when(serviceTypes.findById(10L)).thenReturn(Optional.of(serviceType(true)));
        doThrow(new NotFoundException("Equipment 77 not found")).when(customers).requireOwnedEquipment(5L, 77L);

        assertThatThrownBy(() -> service().create(CUSTOMER, createRequest(null, null, 77L)))
                .isInstanceOf(NotFoundException.class);
        verify(requests, never()).save(any());
    }

    @Test
    void createRejectsCoordinatesOutOfRange() {
        CreateRequestRequest bad = new CreateRequestRequest(10L, null, null, "Tilzes 1", "Siauliai",
                123.0, 23.31, null, null, Urgency.NORMAL);

        assertThatThrownBy(() -> service().create(CUSTOMER, bad)).isInstanceOf(BadRequestException.class);
    }

    // ---- visibility

    @Test
    void customerCannotSeeSomeoneElsesRequest() {
        when(requests.findById(1L)).thenReturn(Optional.of(existingRequest(1, 5)));

        assertThatThrownBy(() -> service().get(OTHER_CUSTOMER, 1L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void dispatcherCanSeeAnyRequest() {
        when(requests.findById(1L)).thenReturn(Optional.of(existingRequest(1, 5)));

        assertThat(service().get(DISPATCHER, 1L).id()).isEqualTo(1L);
    }

    // ---- cancelling

    @Test
    void ownerCanCancelAndTheChangeIsRecorded() {
        ServiceRequest request = existingRequest(1, 5);
        when(requests.findById(1L)).thenReturn(Optional.of(request));

        ServiceRequestDto dto = service().cancel(CUSTOMER, 1L, "  Fixed it myself ");

        assertThat(dto.status()).isEqualTo(RequestStatus.CANCELLED);
        assertThat(dto.cancelReason()).isEqualTo("Fixed it myself");
        ArgumentCaptor<RequestStatusHistory> saved = ArgumentCaptor.forClass(RequestStatusHistory.class);
        verify(history).save(saved.capture());
        assertThat(saved.getValue().getFromStatus()).isEqualTo(RequestStatus.NEW);
        assertThat(saved.getValue().getToStatus()).isEqualTo(RequestStatus.CANCELLED);
    }

    @Test
    void otherCustomerCannotCancel() {
        when(requests.findById(1L)).thenReturn(Optional.of(existingRequest(1, 5)));

        assertThatThrownBy(() -> service().cancel(OTHER_CUSTOMER, 1L, null)).isInstanceOf(NotFoundException.class);
        verify(history, never()).save(any());
    }

    @Test
    void completedRequestCannotBeCancelled() {
        ServiceRequest request = existingRequest(1, 5);
        request.moveTo(RequestStatus.SCHEDULED, NOW);
        request.moveTo(RequestStatus.IN_PROGRESS, NOW);
        request.moveTo(RequestStatus.COMPLETED, NOW);
        when(requests.findById(1L)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service().cancel(CUSTOMER, 1L, null)).isInstanceOf(ConflictException.class);
        verify(history, never()).save(any());
    }

    @Test
    void cancellingAScheduledRequestAlsoReleasesTheTechniciansTime() {
        ServiceRequest request = existingRequest(1, 5);
        request.moveTo(RequestStatus.SCHEDULED, NOW);
        Appointment visit = new Appointment(1L, 3L, NOW.plusSeconds(3600), NOW.plusSeconds(7200), 0,
                AppointmentStatus.CONFIRMED, true, "assigned");
        ReflectionTestUtils.setField(visit, "id", 100L);
        when(requests.findById(1L)).thenReturn(Optional.of(request));
        when(appointments.findByRequestIdAndStatusNot(1L, AppointmentStatus.CANCELLED)).thenReturn(Optional.of(visit));

        service().cancel(CUSTOMER, 1L, null);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.CANCELLED);
        assertThat(visit.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        verify(workOrders).closeFor(100L);           // its work order is cancelled as well
    }

    @Test
    void cancellingAScheduledRequestTellsTheNotificationServiceWhichVisitWasCancelled() {
        ServiceRequest request = existingRequest(1, 5);
        request.moveTo(RequestStatus.SCHEDULED, NOW);
        Appointment visit = new Appointment(1L, 3L, NOW.plusSeconds(3600), NOW.plusSeconds(7200), 0,
                AppointmentStatus.CONFIRMED, true, "assigned");
        ReflectionTestUtils.setField(visit, "id", 100L);
        when(requests.findById(1L)).thenReturn(Optional.of(request));
        when(appointments.findByRequestIdAndStatusNot(1L, AppointmentStatus.CANCELLED)).thenReturn(Optional.of(visit));

        service().cancel(DISPATCHER, 1L, "Customer called");

        // the dispatcher is the actor, so the customer and the technician are the recipients
        verify(notifications).visitCancelled(request, visit, Cause.REQUEST_CANCELLED, 9L);
    }

    @Test
    void cancellingARequestWithoutAVisitSendsNoNotification() {
        ServiceRequest request = existingRequest(1, 5);
        when(requests.findById(1L)).thenReturn(Optional.of(request));

        service().cancel(CUSTOMER, 1L, null);

        verify(notifications, never()).visitCancelled(any(), any(), any(), any());
    }
}
