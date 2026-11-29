package com.algocraft.codecraft.service.research;

import java.net.URI;

/** Downloads a page and returns its readable text. Never throws for HTTP or network failures. */
public interface WebPageFetcher {

  FetchedPage fetch(URI url);

  /**
   * @param ok true when readable text was obtained
   * @param httpStatus final HTTP status, or null when the request never completed
   * @param title page title, if any
   * @param text extracted text (may be truncated)
   * @param error short reason when not ok
   */
  record FetchedPage(boolean ok, Integer httpStatus, String title, String text, String error) {

    public static FetchedPage failed(Integer status, String error) {
      return new FetchedPage(false, status, null, null, error);
    }
  }
}
