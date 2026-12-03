package edu.css.purchases.client;

import edu.css.purchases.domain.BudgetCheckPort;
import edu.css.purchases.domain.DownstreamRejected;
import edu.css.purchases.domain.DownstreamUnavailable;
import edu.css.purchases.domain.RequestId;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class BudgetClient implements BudgetCheckPort {

  private final RestClient restClient;

  public BudgetClient(RestClient supplierRestClient) {
    this.restClient = supplierRestClient;
  }

  @Override
  public void check(RequestId id) {
    try {
      restClient.post()
          .uri("/budget-checks")
          .body(new BudgetCheckRequest(id.value()))
          .retrieve()
          .toBodilessEntity();
    } catch (ResourceAccessException exception) {
      throw new DownstreamUnavailable("downstream unavailable", exception);
    } catch (RestClientResponseException exception) {
      int status = exception.getStatusCode().value();
      if (status == 429 || status >= 500) {
        throw new DownstreamUnavailable("downstream " + status, exception);
      }
      if (exception.getStatusCode().is4xxClientError()) {
        throw new DownstreamRejected("downstream " + status, exception);
      }
      throw exception;
    }
  }

  private record BudgetCheckRequest(String requestId) {}
}
