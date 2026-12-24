import Foundation
#if canImport(UIKit)
import UIKit
#endif
#if canImport(Network)
import Network
#endif
#if os(iOS)
import os
#endif

/// Reads what iOS lets an app or widget extension know about the phone: battery, storage,
/// memory, network, Low Power Mode, heat and the device. Ringer mode, the next alarm and Do Not
/// Disturb are not shared with apps on iOS, so widgets that use them get nil there.
///
/// No permission prompts: all of this is readable without asking. Widget extensions get the
/// battery level only when the system shares it (it can be -1); then battery is nil.
public enum IOSSystemInfo {
    /// Everything at once. Call it while building a timeline, not while drawing.
    public static func current(uses: [String]? = nil) -> SystemInfo {
        let wants = { (c: String) in uses?.contains(c) ?? true }
        var info = SystemInfo()
        if wants("battery") { info.battery = battery() }
        if wants("storage") { info.storage = storage() }
        if wants("memory") { info.memory = memory() }
        if wants("network") { info.network = NetworkWatch.shared.snapshot }
        if wants("power") || wants("battery") { info.power = power() }
        if wants("device") { info.device = device() }
        return info
    }

    public static func battery() -> SystemInfo.Battery? {
        #if canImport(UIKit) && !os(watchOS)
        let d = UIDevice.current
        let was = d.isBatteryMonitoringEnabled
        d.isBatteryMonitoringEnabled = true
        defer { d.isBatteryMonitoringEnabled = was }
        guard d.batteryLevel >= 0 else { return nil }
        let charging = d.batteryState == .charging || d.batteryState == .full
        return SystemInfo.Battery(level: Int((d.batteryLevel * 100).rounded()), charging: charging,
                                  plugged: charging ? "power" : nil, saver: ProcessInfo.processInfo.isLowPowerModeEnabled)
        #else
        return nil
        #endif
    }

    public static func storage() -> SystemInfo.Storage? {
        let home = URL(fileURLWithPath: NSHomeDirectory())
        guard let v = try? home.resourceValues(forKeys: [.volumeTotalCapacityKey, .volumeAvailableCapacityForImportantUsageKey, .volumeAvailableCapacityKey]),
              let total = v.volumeTotalCapacity, total > 0 else { return nil }
        let free = v.volumeAvailableCapacityForImportantUsage ?? Int64(v.volumeAvailableCapacity ?? 0)
        let used = Int64(total) - free
        return SystemInfo.Storage(totalBytes: Int64(total), freeBytes: free, usedBytes: used,
                                  usedFraction: (Double(used) / Double(total) * 100).rounded() / 100)
    }

    public static func memory() -> SystemInfo.Memory {
        var avail: Int64?
        #if os(iOS)
        if #available(iOS 13.0, *) { avail = Int64(os_proc_available_memory()) }
        #endif
        let total = Int64(ProcessInfo.processInfo.physicalMemory)
        // os_proc_available_memory is what this process may still use, not the phone's free memory.
        return SystemInfo.Memory(totalBytes: total, availBytes: nil, usedFraction: nil, low: (avail ?? Int64.max) < 50_000_000)
    }

    public static func power() -> SystemInfo.Power {
        let thermal: String
        switch ProcessInfo.processInfo.thermalState {
        case .nominal: thermal = "nominal"
        case .fair: thermal = "fair"
        case .serious: thermal = "serious"
        case .critical: thermal = "critical"
        @unknown default: thermal = "nominal"
        }
        return SystemInfo.Power(saver: ProcessInfo.processInfo.isLowPowerModeEnabled, thermal: thermal)
    }

    public static func device() -> SystemInfo.Device {
        let p = ProcessInfo.processInfo
        let v = p.operatingSystemVersion
        let version = v.patchVersion > 0 ? "\(v.majorVersion).\(v.minorVersion).\(v.patchVersion)" : "\(v.majorVersion).\(v.minorVersion)"
        #if canImport(UIKit) && !os(watchOS)
        let model = UIDevice.current.model
        let os = UIDevice.current.systemName
        #else
        let model = "Mac"
        let os = "macOS"
        #endif
        return SystemInfo.Device(platform: "ios", model: model, os: os, osVersion: version,
                                 uptimeMs: Int64(p.systemUptime * 1000))
    }
}

/// Keeps the latest network path. NWPathMonitor answers a moment after it starts, so the first
/// read can be nil; start it early with `NetworkWatch.shared.start()`.
public final class NetworkWatch: @unchecked Sendable {
    public static let shared = NetworkWatch()
    private let lock = NSLock()
    private var latest: SystemInfo.Network?
    #if canImport(Network)
    private var monitor: NWPathMonitor?
    #endif

    public var snapshot: SystemInfo.Network? {
        start()
        lock.lock(); defer { lock.unlock() }
        return latest
    }

    public func start() {
        #if canImport(Network)
        lock.lock(); defer { lock.unlock() }
        guard monitor == nil else { return }
        let m = NWPathMonitor()
        m.pathUpdateHandler = { [weak self] path in
            let type: String
            if path.status != .satisfied { type = "none" }
            else if path.usesInterfaceType(.wifi) { type = "wifi" }
            else if path.usesInterfaceType(.cellular) { type = "cellular" }
            else if path.usesInterfaceType(.wiredEthernet) { type = "ethernet" }
            else { type = "other" }
            let vpn = path.availableInterfaces.contains { $0.type == .other && $0.name.hasPrefix("utun") }
            let n = SystemInfo.Network(connected: path.status == .satisfied, type: type,
                                       metered: path.isExpensive || path.isConstrained, vpn: vpn)
            self?.lock.lock(); self?.latest = n; self?.lock.unlock()
        }
        m.start(queue: DispatchQueue(label: "dotwidget.network"))
        monitor = m
        #endif
    }
}
