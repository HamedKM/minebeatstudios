import Foundation
import Capacitor
import AVFoundation
import UIKit
import UserNotifications
#if canImport(AlarmKit)
import AlarmKit
import AppIntents
import SwiftUI
#endif

/// Pont entre la page du réveil et iOS.
/// iOS 26 et plus : vraies alarmes système (AlarmKit), qui sonnent même verrouillé ou en silencieux.
/// Avant iOS 26 : notification avec son (30 secondes au plus, coupée par le mode silencieux).
@objc(ReveilAlarmPlugin)
public class ReveilAlarmPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "ReveilAlarmPlugin"
    public let jsName = "ReveilAlarm"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "schedule", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "getLaunchAlarm", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "stopSound", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "dismiss", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "askPermissions", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "keepAwake", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "setBrightness", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "setTorch", returnType: CAPPluginReturnPromise)
    ]

    private let defaults = UserDefaults.standard
    private var savedBrightness: CGFloat?
    static let launchKey = "reveilLaunchAlarm"
    static let idsKey = "reveilAlarmIds"

    public override func load() {
        // Lecteur audio : le son passe même avec le bouton silencieux, et continue écran verrouillé.
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .default, options: [])
        try? AVAudioSession.sharedInstance().setActive(true)
        copySoundToLibrary()
        NotificationCenter.default.addObserver(self, selector: #selector(didBecomeActive), name: UIApplication.didBecomeActiveNotification, object: nil)
    }

    @objc private func didBecomeActive() {
        if let id = defaults.string(forKey: ReveilAlarmPlugin.launchKey) {
            notifyListeners("alarmFired", data: ["id": id], retainUntilConsumed: true)
        }
    }

    /// Les sons d'alerte iOS sont cherchés dans Library/Sounds : on y copie la sonnerie de secours.
    private func copySoundToLibrary() {
        let fm = FileManager.default
        guard let lib = fm.urls(for: .libraryDirectory, in: .userDomainMask).first else { return }
        let dir = lib.appendingPathComponent("Sounds", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        let dest = dir.appendingPathComponent("alarm_backup.wav")
        if fm.fileExists(atPath: dest.path) { return }
        let bundles = [Bundle.main, Bundle(for: ReveilAlarmPlugin.self)]
        for b in bundles {
            if let src = b.url(forResource: "alarm_backup", withExtension: "wav") {
                try? fm.copyItem(at: src, to: dest)
                return
            }
        }
    }

    @objc func schedule(_ call: CAPPluginCall) {
        let list = call.getArray("alarms", JSObject.self) ?? []
        let items: [(String, Date, String)] = list.compactMap { o in
            guard let id = o["id"] as? String, let at = o["at"] as? Double else { return nil }
            let label = (o["label"] as? String) ?? "Réveil"
            return (id, Date(timeIntervalSince1970: at / 1000), label)
        }.filter { $0.1 > Date() }
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            Task {
                do {
                    try await ReveilAlarmKit.replaceAll(items)
                    call.resolve(["mode": "alarmkit"])
                } catch {
                    self.scheduleNotifications(items)
                    call.resolve(["mode": "notification", "error": error.localizedDescription])
                }
            }
            return
        }
        #endif
        scheduleNotifications(items)
        call.resolve(["mode": "notification"])
    }

    private func scheduleNotifications(_ items: [(String, Date, String)]) {
        let center = UNUserNotificationCenter.current()
        let old = defaults.stringArray(forKey: ReveilAlarmPlugin.idsKey) ?? []
        center.removePendingNotificationRequests(withIdentifiers: old)
        var ids: [String] = []
        for (id, date, label) in items {
            let content = UNMutableNotificationContent()
            content.title = label
            content.body = "C'est l'heure de se réveiller"
            content.sound = UNNotificationSound(named: UNNotificationSoundName("alarm_backup.wav"))
            content.userInfo = ["reveilAlarmId": id]
            if #available(iOS 15.0, *) { content.interruptionLevel = .timeSensitive }
            let comps = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute, .second], from: date)
            let req = UNNotificationRequest(identifier: "reveil." + id, content: content, trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false))
            center.add(req)
            ids.append("reveil." + id)
        }
        defaults.set(ids, forKey: ReveilAlarmPlugin.idsKey)
    }

    @objc func getLaunchAlarm(_ call: CAPPluginCall) {
        call.resolve(["id": defaults.string(forKey: ReveilAlarmPlugin.launchKey) as Any])
    }

    /// La page a pris le relais : on arrête l'alarme système.
    @objc func stopSound(_ call: CAPPluginCall) {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) { ReveilAlarmKit.stopAlerting() }
        #endif
        call.resolve()
    }

    @objc func dismiss(_ call: CAPPluginCall) {
        defaults.removeObject(forKey: ReveilAlarmPlugin.launchKey)
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) { ReveilAlarmKit.stopAlerting() }
        #endif
        UNUserNotificationCenter.current().removeAllDeliveredNotifications()
        call.resolve()
    }

    @objc func askPermissions(_ call: CAPPluginCall) {
        #if canImport(AlarmKit)
        if #available(iOS 26.0, *) {
            Task {
                let ok = await ReveilAlarmKit.authorize()
                call.resolve(["alarms": ok])
            }
            return
        }
        #endif
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { ok, _ in
            call.resolve(["alarms": ok])
        }
    }

    @objc func keepAwake(_ call: CAPPluginCall) {
        let on = call.getBool("on") ?? true
        DispatchQueue.main.async { UIApplication.shared.isIdleTimerDisabled = on }
        call.resolve()
    }

    /// Luminosité de 0 à 1 ; -1 remet la luminosité d'avant.
    @objc func setBrightness(_ call: CAPPluginCall) {
        let level = call.getDouble("level") ?? -1
        DispatchQueue.main.async {
            if level < 0 {
                if let b = self.savedBrightness { UIScreen.main.brightness = b; self.savedBrightness = nil }
            } else {
                if self.savedBrightness == nil { self.savedBrightness = UIScreen.main.brightness }
                UIScreen.main.brightness = CGFloat(max(0.0, min(1.0, level)))
            }
        }
        call.resolve()
    }

    /// Lampe torche progressive : 0 = éteinte, jusqu'à 1 = pleine puissance.
    @objc func setTorch(_ call: CAPPluginCall) {
        let level = call.getDouble("level") ?? 0
        guard let dev = AVCaptureDevice.default(for: .video), dev.hasTorch else { call.resolve(); return }
        do {
            try dev.lockForConfiguration()
            if level <= 0 { dev.torchMode = .off } else { try dev.setTorchModeOn(level: Float(max(0.01, min(1.0, level)))) }
            dev.unlockForConfiguration()
        } catch { }
        call.resolve()
    }
}

#if canImport(AlarmKit)
@available(iOS 26.0, *)
struct ReveilAlarmMeta: AlarmMetadata {}

/// Bouton « Ouvrir » de l'alarme : ouvre l'app, qui lance alors la radio, la télé ou la vidéo choisie.
@available(iOS 26.0, *)
struct OpenReveilIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Ouvrir Radio Réveil"
    static var openAppWhenRun: Bool = true
    @Parameter(title: "Réveil") var alarmID: String
    init() { alarmID = "" }
    init(alarmID: String) { self.alarmID = alarmID }
    func perform() async throws -> some IntentResult {
        UserDefaults.standard.set(alarmID, forKey: ReveilAlarmPlugin.launchKey)
        return .result()
    }
}

@available(iOS 26.0, *)
enum ReveilAlarmKit {
    static let mapKey = "reveilAlarmKitMap"

    static func authorize() async -> Bool {
        switch AlarmManager.shared.authorizationState {
        case .authorized: return true
        case .denied: return false
        default:
            let s = try? await AlarmManager.shared.requestAuthorization()
            return s == .authorized
        }
    }

    static func replaceAll(_ items: [(String, Date, String)]) async throws {
        guard await authorize() else { throw NSError(domain: "ReveilAlarm", code: 1, userInfo: [NSLocalizedDescriptionKey: "Alarmes refusées"]) }
        let d = UserDefaults.standard
        let old = d.dictionary(forKey: mapKey) as? [String: String] ?? [:]
        for (_, u) in old { if let uuid = UUID(uuidString: u) { try? AlarmManager.shared.cancel(id: uuid) } }
        var map: [String: String] = [:]
        for (id, date, label) in items {
            let uuid = UUID()
            let alert = AlarmPresentation.Alert(
                title: LocalizedStringResource(stringLiteral: label),
                stopButton: AlarmButton(text: "Arrêter", textColor: .white, systemImageName: "stop.circle"),
                secondaryButton: AlarmButton(text: "Ouvrir", textColor: .white, systemImageName: "radio"),
                secondaryButtonBehavior: .custom)
            let attrs = AlarmAttributes<ReveilAlarmMeta>(presentation: AlarmPresentation(alert: alert), tintColor: .orange)
            let config = AlarmManager.AlarmConfiguration<ReveilAlarmMeta>.alarm(
                schedule: .fixed(date),
                attributes: attrs,
                secondaryIntent: OpenReveilIntent(alarmID: id),
                sound: .named("alarm_backup.wav"))
            _ = try await AlarmManager.shared.schedule(id: uuid, configuration: config)
            map[id] = uuid.uuidString
        }
        d.set(map, forKey: mapKey)
    }

    static func stopAlerting() {
        guard let alarms = try? AlarmManager.shared.alarms else { return }
        for a in alarms where a.state == .alerting { try? AlarmManager.shared.stop(id: a.id) }
    }
}
#endif
