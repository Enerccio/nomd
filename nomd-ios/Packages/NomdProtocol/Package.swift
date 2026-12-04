// swift-tools-version: 6.0
import PackageDescription

// The protocol of nomd in Swift. Sources/NomdProtocol/Generated and Tests/NomdProtocolTests/Generated are written by
// SwiftGenerator (nomd-protocol) from the JSON Schemas: `mvn -Pswift process-test-classes -pl nomd-protocol`.
// The other files are written by hand.
let package = Package(
    name: "NomdProtocol",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "NomdProtocol", targets: ["NomdProtocol"]),
    ],
    targets: [
        .target(name: "NomdProtocol"),
        .testTarget(name: "NomdProtocolTests", dependencies: ["NomdProtocol"]),
    ]
)
