package com.algocraft.codecraft.exception;

/** This month's AI spend has reached the configured limit; no further paid calls are made. */
public class BudgetExceededException extends NonRetryableException {

  public BudgetExceededException(String message) {
    super(message);
  }
}
