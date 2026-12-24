import Foundation

/// One spec loaded from disk: a bundled sample or one your app saved.
public struct CatalogEntry: Identifiable, Sendable {
    public let id: String
    public let title: String
    public let spec: DotWidgetSpec
    public let json: Data
}

/// Loads every valid DotWidget JSON file from a folder. Files that fail to parse or validate
/// are skipped, so a bad download never reaches a renderer.
///
/// Typical use: copy a folder of specs into your app and widget extension as a folder
/// reference, then `SpecCatalog.bundled(folder: "samples")`. Apps that let users save specs
/// can point a second catalog at an App Group container directory they own.
public enum SpecCatalog {
    /// Specs in a folder reference inside a bundle.
    public static func bundled(folder: String, bundle: Bundle = .main, idPrefix: String = "") -> [CatalogEntry] {
        guard let dir = bundle.url(forResource: folder, withExtension: nil) else { return [] }
        return load(directory: dir, idPrefix: idPrefix)
    }

    /// Specs in a directory, sorted by file name.
    public static func load(directory: URL, idPrefix: String = "") -> [CatalogEntry] {
        let files = (try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil)) ?? []
        return files
            .filter { $0.pathExtension == "json" }
            .sorted { $0.lastPathComponent < $1.lastPathComponent }
            .compactMap { file in
                guard let data = try? Data(contentsOf: file) else { return nil }
                let (spec, result) = DotWidgetValidator.validate(json: data)
                guard let spec, result.isValid else { return nil }
                let stem = file.deletingPathExtension().lastPathComponent
                return CatalogEntry(id: idPrefix + stem, title: title(stem), spec: spec, json: data)
            }
    }

    /// "07-countdown-new-year" -> "Countdown new year".
    public static func title(_ stem: String) -> String {
        var words = stem.split(separator: "-").map(String.init)
        if let first = words.first, first.allSatisfy(\.isNumber) { words.removeFirst() }
        let text = words.joined(separator: " ")
        return text.prefix(1).uppercased() + text.dropFirst()
    }
}

public extension WeatherSnapshot {
    /// Sample values for previews and demos.
    static let demo = WeatherSnapshot(tempC: 29, highC: 31, lowC: 24, condition: "Partly cloudy", icon: "cloud", place: "Kochi")
}

public extension QuoteSnapshot {
    /// Sample values for previews and demos.
    static let demo = QuoteSnapshot(text: "Well begun is half done.", author: "Aristotle")
}
