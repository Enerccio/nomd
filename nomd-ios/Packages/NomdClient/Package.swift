// swift-tools-version: 6.0
import PackageDescription

// The client of a nomd server for the iOS app: the HTTP API (/api/v1) and the login of the device (OAuth: login and
// password, the pairing QR, refresh). No UI and nothing beyond Foundation (and the Keychain), so `swift test` runs it on the Mac.
let package = Package(
    name: "NomdClient",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "NomdClient", targets: ["NomdClient"]),
    ],
    dependencies: [
        .package(path: "../NomdProtocol"),
    ],
    targets: [
        .target(name: "NomdClient", dependencies: [.product(name: "NomdProtocol", package: "NomdProtocol")]),
        .testTarget(name: "NomdClientTests", dependencies: ["NomdClient"]),
    ]
)
