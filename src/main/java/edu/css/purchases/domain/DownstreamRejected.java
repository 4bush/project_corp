package edu.css.purchases.domain;

public class DownstreamRejected extends RuntimeException {

  public DownstreamRejected(String message) {
    super(message);
  }

  public DownstreamRejected(String message, Throwable cause) {
    super(message, cause);
  }
}
