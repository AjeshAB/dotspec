// swift-tools-version:5.9
// DotSpec for iOS: the model, strict parser, validator, binding resolver and a SwiftUI
// renderer for WidgetKit. Add this repository as a Swift package and depend on DotSpecKit.
import PackageDescription

let package = Package(
    name: "DotSpec",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "DotSpecKit", targets: ["DotSpecKit"])],
    targets: [
        .target(name: "DotSpecKit", path: "ios/DotSpecKit/Sources/DotSpecKit"),
        .testTarget(
            name: "DotSpecKitTests",
            dependencies: ["DotSpecKit"],
            path: "ios/DotSpecKit/Tests/DotSpecKitTests"
        ),
    ]
)
