// swift-tools-version:5.9
// DotWidget for iOS: the model, strict parser, validator, binding resolver and a SwiftUI
// renderer for WidgetKit. Add this repository as a Swift package and depend on DotWidgetKit.
import PackageDescription

let package = Package(
    name: "DotWidget",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "DotWidgetKit", targets: ["DotWidgetKit"])],
    targets: [
        .target(name: "DotWidgetKit", path: "ios/DotWidgetKit/Sources/DotWidgetKit"),
        .testTarget(
            name: "DotWidgetKitTests",
            dependencies: ["DotWidgetKit"],
            path: "ios/DotWidgetKit/Tests/DotWidgetKitTests"
        ),
    ]
)
