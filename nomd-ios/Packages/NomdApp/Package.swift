// swift-tools-version: 6.0
import PackageDescription

// The iOS app's own code: the session (login, pairing), the screens of the diary, foods, recipes, supplements,
// kitchenware, statistics and the profile, and the assistant. The Xcode project is only a shell around `RootView`.
// iOS only (its screens use iOS modifiers), so it has no `swift test` on the Mac: the logic it tests lives in NomdClient.
let package = Package(
    name: "NomdApp",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "NomdApp", targets: ["NomdApp"]),
    ],
    dependencies: [
        .package(path: "../NomdProtocol"),
        .package(path: "../NomdClient"),
    ],
    targets: [
        .target(name: "NomdApp", dependencies: [
            .product(name: "NomdProtocol", package: "NomdProtocol"),
            .product(name: "NomdClient", package: "NomdClient"),
        ]),
    ]
)
