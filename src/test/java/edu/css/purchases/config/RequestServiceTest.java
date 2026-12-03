package edu.css.purchases.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.css.purchases.domain.BudgetCheckPort;
import edu.css.purchases.domain.DownstreamRejected;
import edu.css.purchases.domain.DownstreamUnavailable;
import edu.css.purchases.domain.PurchaseRequest;
import edu.css.purchases.domain.RequestId;
import edu.css.purchases.domain.RequestPolicy;
import edu.css.purchases.domain.RequestStatus;
import edu.css.purchases.domain.TransitionRule;
import edu.css.purchases.persistence.RequestJdbc;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

  private static final RequestId ID =
      new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");

  @Mock RequestJdbc requests;
  @Mock BudgetCheckPort budget;

  private RequestService service;

  @BeforeEach
  void setUp() {
    service = new RequestService(
        new TransitionRule(), new RequestPolicy(new TransitionRule()), requests, budget);
  }

  @Test
  void unavailableBudgetLeavesRequestDraft() {
    when(requests.findById(ID.uuid()))
        .thenReturn(Optional.of(new PurchaseRequest(ID, "PR-30", RequestStatus.DRAFT, "title")));
    org.mockito.Mockito.doThrow(new DownstreamUnavailable("unavailable"))
        .when(budget).check(ID);

    assertThrows(DownstreamUnavailable.class, () -> service.approve(ID, "manager"));
    verify(requests, never()).updateStatus(ID.uuid(), RequestStatus.DRAFT, RequestStatus.APPROVED);
  }

  @Test
  void rejectedBudgetLeavesRequestDraft() {
    when(requests.findById(ID.uuid()))
        .thenReturn(Optional.of(new PurchaseRequest(ID, "PR-31", RequestStatus.DRAFT, "title")));
    org.mockito.Mockito.doThrow(new DownstreamRejected("rejected"))
        .when(budget).check(ID);

    assertThrows(DownstreamRejected.class, () -> service.approve(ID, "manager"));
    verify(requests, never()).updateStatus(ID.uuid(), RequestStatus.DRAFT, RequestStatus.APPROVED);
  }

  @Test
  void successfulBudgetApprovesOnceAndRepeatDoesNotCallBudget() {
    when(requests.findById(ID.uuid()))
        .thenReturn(Optional.of(new PurchaseRequest(ID, "PR-32", RequestStatus.DRAFT, "title")))
        .thenReturn(Optional.of(new PurchaseRequest(ID, "PR-32", RequestStatus.APPROVED, "title")));
    when(requests.updateStatus(ID.uuid(), RequestStatus.DRAFT, RequestStatus.APPROVED))
        .thenReturn(1);

    assertEquals(RequestStatus.APPROVED, service.approve(ID, "manager").status());
    assertThrows(IllegalStateException.class, () -> service.approve(ID, "manager"));
    verify(budget).check(ID);
    verify(requests).updateStatus(ID.uuid(), RequestStatus.DRAFT, RequestStatus.APPROVED);
  }
}
