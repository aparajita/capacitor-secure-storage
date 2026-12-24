//
//  KeychainError.swift
//  @aparajita/capacitor-secure-storage
//

import Capacitor

/// A failure of a storage call. `code` is the name of the matching
/// `StorageErrorType` in definitions.ts.
enum KeychainError: Error {
  case missingKey
  case invalidData
  case osError(OSStatus)
  case unknownError
  case missingPrefix

  var code: String {
    switch self {
    case .missingKey: "missingKey"
    case .invalidData: "invalidData"
    case .osError: "osError"
    case .unknownError: "unknownError"
    case .missingPrefix: "missingPrefix"
    }
  }

  var message: String {
    switch self {
    case .missingKey: "Missing or empty key param"
    case .invalidData: "The data is in an invalid format"
    case let .osError(status): "An OS error occurred (\(status))"
    case .unknownError: "An unknown error occurred"
    case .missingPrefix: "Missing or empty prefix param"
    }
  }

  func reject(_ call: CAPPluginCall) {
    call.reject(message, code)
  }
}
