// swift-tools-version: 5.9
import PackageDescription

let package = Package(
  name: "AparajitaCapacitorSecureStorage",
  platforms: [.iOS(.v16)],
  products: [
    .library(
      name: "AparajitaCapacitorSecureStorage",
      targets: ["SecureStoragePlugin"]
    )
  ],
  dependencies: [
    .package(name: "capacitor-ios", path: "demo/ios/App/CapApp-SPM/symlinks/capacitor-ios"),
    .package(url: "https://github.com/evgenyneu/keychain-swift.git", "21.0.0"..<"25.0.0")
  ],
  targets: [
    .target(
      name: "SecureStoragePlugin",
      dependencies: [
        .product(name: "Capacitor", package: "capacitor-ios"),
        .product(name: "KeychainSwift", package: "keychain-swift")
      ],
      path: "ios/Sources/SecureStoragePlugin"
    )
  ]
)
