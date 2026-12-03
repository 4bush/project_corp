package edu.css.purchases.config;

import edu.css.purchases.domain.DuplicateRequest;
import edu.css.purchases.domain.BudgetCheckPort;
import edu.css.purchases.domain.DownstreamUnavailable;
import edu.css.purchases.domain.PurchaseRequest;
import edu.css.purchases.domain.RequestId;
import edu.css.purchases.domain.RequestNotFoundException;
import edu.css.purchases.domain.RequestPolicy;
import edu.css.purchases.domain.RequestStatus;
import edu.css.purchases.domain.Rule;
import edu.css.purchases.persistence.RequestJdbc;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RequestService {

  private static final Logger log = LoggerFactory.getLogger(RequestService.class);

  private final Rule rules;
  private final RequestPolicy requestPolicy;
  private final RequestJdbc requests;
  private final BudgetCheckPort budget;

  public RequestService(
      Rule rules, RequestPolicy requestPolicy, RequestJdbc requests, BudgetCheckPort budget) {
    this.rules = rules;
    this.requestPolicy = requestPolicy;
    this.requests = requests;
    this.budget = budget;
  }

  public RequestStatus move(RequestStatus from, RequestStatus to) {
    rules.check(from, to);
    return to;
  }

  /** One transaction per call. The first call commits, the second one with the same key throws. */
  @Transactional
  public void register(RequestId id, String businessKey, String title) {
    if (businessKey == null || businessKey.isBlank()) {
      throw new IllegalArgumentException("business key must not be blank");
    }
    try {
      requests.insert(id.uuid(), businessKey, RequestStatus.DRAFT.name(), title);
    } catch (DuplicateKeyException ex) { // SQLState 23505 (subclass of DataIntegrityViolationException)
      throw new DuplicateRequest(businessKey);
    }
  }

  public PurchaseRequest findById(RequestId id) {
    return requests.findById(id.uuid())
        .orElseThrow(() -> new RequestNotFoundException(id.value()));
  }

  @PreAuthorize("hasRole('MANAGER')")
  public PurchaseRequest approve(RequestId id, String username) {
    PurchaseRequest current = findById(id);
    RequestStatus next = requestPolicy.move(current.status(), RequestStatus.APPROVED);
    try {
      budget.check(id);
    } catch (DownstreamUnavailable exception) {
      log.info("downstream unavailable");
      throw exception;
    }
    if (requests.updateStatus(id.uuid(), current.status(), next) != 1) {
      throw new IllegalStateException(
          "move not allowed: " + current.status() + " -> " + next);
    }
    log.info("Purchase request {} approved by {}", current.businessKey(), username);
    return new PurchaseRequest(current.id(), current.businessKey(), next, current.title());
  }

  /** One transaction, two INSERTs. The second fails -> rollback -> nothing is saved. */
  @Transactional
  public void insertTwice(String businessKey) {
    requests.insert(UUID.randomUUID(), businessKey, RequestStatus.DRAFT.name(), "Laptops");
    try {
      requests.insert(UUID.randomUUID(), businessKey, RequestStatus.DRAFT.name(), "Laptops again");
    } catch (DuplicateKeyException ex) {
      throw new DuplicateRequest(businessKey); // unchecked -> rollback
    }
  }
}
