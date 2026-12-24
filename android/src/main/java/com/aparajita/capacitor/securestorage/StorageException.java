package com.aparajita.capacitor.securestorage;

import com.getcapacitor.PluginCall;

/**
 * A failure of a storage call.
 */
public class StorageException extends Exception {

  private final ErrorKind kind;

  StorageException(ErrorKind kind) {
    super(kind.message);
    this.kind = kind;
  }

  StorageException(ErrorKind kind, Throwable cause) {
    super(
      String.format("%s (%s)", kind.message, cause.getClass().getSimpleName()),
      cause
    );
    this.kind = kind;
  }

  public void rejectCall(PluginCall call) {
    call.reject(getMessage(), kind.name());
  }

  /**
   * Each name is that of the matching StorageErrorType in definitions.ts.
   */
  public enum ErrorKind {
    missingKey("Missing or empty key param"),
    invalidData("The data in the store is in an invalid format"),
    osError("An OS error occurred"),
    unknownError("An unknown error occurred"),
    missingPrefix("Missing or empty prefix param");

    private final String message;

    ErrorKind(String message) {
      this.message = message;
    }
  }
}
