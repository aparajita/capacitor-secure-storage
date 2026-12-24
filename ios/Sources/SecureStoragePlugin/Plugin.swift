import Capacitor
import Foundation
import KeychainSwift

@objc(SecureStorage)
public class SecureStorage: CAPPlugin, CAPBridgedPlugin {
  public let identifier = "SecureStorage"
  public let jsName = "SecureStorage"
  public let pluginMethods: [CAPPluginMethod] = [
    .init(#selector(internalSetItem)),
    .init(#selector(internalGetItem)),
    .init(#selector(internalRemoveItem)),
    .init(#selector(internalClearItemsWithPrefix)),
    .init(#selector(internalGetPrefixedKeys))
  ]

  /// Indexed by the value of KeychainAccess in definitions.ts.
  static let accessOptions: [KeychainSwiftAccessOptions] = [
    .accessibleWhenUnlocked,
    .accessibleWhenUnlockedThisDeviceOnly,
    .accessibleAfterFirstUnlock,
    .accessibleAfterFirstUnlockThisDeviceOnly,
    .accessibleWhenPasscodeSetThisDeviceOnly
  ]

  let kKeyOption = "prefixedKey"
  let kDataOption = "data"
  let kSyncOption = "sync"
  let kAccessOption = "access"
  let kPrefixOption = "prefix"
  let keychain = KeychainSwift()

  @objc func internalSetItem(_ call: CAPPluginCall) {
    // The getters will reject the call if the param is missing.
    guard let key = getKeyParam(from: call),
          let data = getDataParam(from: call) else {
      return
    }

    let access = getAccessParam(from: call)

    tryKeychainOp(call) {
      try storeData(data, withKey: key, access: access)
      call.resolve()
    }
  }

  @objc func internalGetItem(_ call: CAPPluginCall) {
    guard let key = getKeyParam(from: call) else {
      return
    }

    tryKeychainOp(call) {
      let data: Any = try getData(withKey: key) ?? NSNull()
      call.resolve(["data": data])
    }
  }

  @objc func internalRemoveItem(_ call: CAPPluginCall) {
    guard let key = getKeyParam(from: call) else {
      return
    }

    tryKeychainOp(call) {
      let success = try deleteData(withKey: key)
      call.resolve(["success": success])
    }
  }

  @objc func internalClearItemsWithPrefix(_ call: CAPPluginCall) {
    guard let prefix = getPrefixParam(from: call) else {
      return
    }

    tryKeychainOp(call) {
      for key in keys(withPrefix: prefix) {
        _ = try deleteData(withKey: key)
      }

      call.resolve()
    }
  }

  @objc func internalGetPrefixedKeys(_ call: CAPPluginCall) {
    guard let prefix = getPrefixParam(from: call) else {
      return
    }

    tryKeychainOp(call) {
      call.resolve(["keys": keys(withPrefix: prefix)])
    }
  }

  func getPrefixParam(from call: CAPPluginCall) -> String? {
    let prefix = call.getString(kPrefixOption, "")

    if !prefix.trimmingCharacters(in: .whitespaces).isEmpty {
      return prefix
    }

    KeychainError.missingPrefix.reject(call)
    return nil
  }

  func getKeyParam(from call: CAPPluginCall) -> String? {
    if let key = call.getString(kKeyOption),
       !key.isEmpty {
      return key
    }

    KeychainError.missingKey.reject(call)
    return nil
  }

  func getDataParam(from call: CAPPluginCall) -> String? {
    if let value = call.getString(kDataOption) {
      return value
    }

    KeychainError.invalidData.reject(call)
    return nil
  }

  func getAccessParam(from call: CAPPluginCall) -> KeychainSwiftAccessOptions? {
    guard let value = call.getInt(kAccessOption),
          SecureStorage.accessOptions.indices.contains(value) else {
      return nil
    }

    return SecureStorage.accessOptions[value]
  }

  func tryKeychainOp(_ call: CAPPluginCall, _ operation: () throws -> Void) {
    keychain.synchronizable = call.getBool(kSyncOption, false)

    do {
      try operation()
    } catch let error as KeychainError {
      error.reject(call)
    } catch {
      KeychainError.unknownError.reject(call)
    }
  }

  func storeData(_ data: String, withKey key: String, access: KeychainSwiftAccessOptions?) throws {
    let success = keychain.set(data, forKey: key, withAccess: access)

    if !success {
      throw KeychainError.osError(keychain.lastResultCode)
    }
  }

  func getData(withKey key: String) throws -> String? {
    if let data = keychain.get(key) {
      return data
    }

    switch keychain.lastResultCode {
    case errSecItemNotFound:
      return nil

    case errSecInvalidEncoding:
      throw KeychainError.invalidData

    default:
      throw KeychainError.osError(keychain.lastResultCode)
    }
  }

  func deleteData(withKey key: String) throws -> Bool {
    let success = keychain.delete(key)

    if !success && keychain.lastResultCode != errSecItemNotFound {
      throw KeychainError.osError(keychain.lastResultCode)
    }

    return success
  }

  func keys(withPrefix prefix: String) -> [String] {
    // When synchronizable, KeychainSwift.allKeys lists a key once for each of
    // the local and iCloud keychains that hold it.
    Array(Set(keychain.allKeys.filter { $0.starts(with: prefix) }))
  }
}
