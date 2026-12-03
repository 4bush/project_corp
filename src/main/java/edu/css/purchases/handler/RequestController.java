package edu.css.purchases.handler;

import edu.css.purchases.config.RequestService;
import edu.css.purchases.domain.PurchaseRequest;
import edu.css.purchases.domain.RequestId;
import edu.css.purchases.domain.RequestStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchase-requests")
public class RequestController {

  private final RequestService service;

  public RequestController(RequestService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<PurchaseRequestResponse> create(
      @Valid @RequestBody PurchaseRequestRequest request) {
    RequestId id = RequestId.newId();
    service.register(id, request.businessKey(), request.title());
    PurchaseRequestResponse response = new PurchaseRequestResponse(
        id.value(), request.businessKey(), RequestStatus.DRAFT, request.title());
    return ResponseEntity.created(URI.create("/api/v1/purchase-requests/" + id.value()))
        .body(response);
  }

  @GetMapping("/{id}")
  public PurchaseRequestResponse getById(@PathVariable String id) {
    RequestId requestId = new RequestId(id);
    requestId.uuid();
    PurchaseRequest request = service.findById(requestId);
    return new PurchaseRequestResponse(
        request.id().value(), request.businessKey(), request.status(), request.title());
  }

  @Operation(summary = "Approve a draft purchase request", responses = {
      @ApiResponse(responseCode = "200", description = "Request approved"),
      @ApiResponse(responseCode = "401", description = "Authentication required"),
      @ApiResponse(responseCode = "403", description = "Manager role required"),
      @ApiResponse(responseCode = "422", description = "Budget check rejected the request"),
      @ApiResponse(responseCode = "503", description = "Budget service unavailable")
  })
  @PostMapping("/{id}/approve")
  public PurchaseRequestResponse approve(@PathVariable String id, Authentication authentication) {
    RequestId requestId = new RequestId(id);
    requestId.uuid();
    PurchaseRequest request = service.approve(requestId, authentication.getName());
    return new PurchaseRequestResponse(
        request.id().value(), request.businessKey(), request.status(), request.title());
  }
}
